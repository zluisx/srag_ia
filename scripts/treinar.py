"""Treino reproduzível: python -m scripts.treinar caminho/do/arquivo.csv [--ano 2026]

Pergunta do modelo (variante A do enunciado): o paciente internado com SRAG precisará de UTI
em algum momento da internação? Atributos: faixa etária, seis sinais e doze comorbidades,
todos registrados na ficha até o dia da admissão.
"""
import argparse
import hashlib
import json
from datetime import datetime, timezone
from pathlib import Path

import joblib
import numpy as np
import pandas as pd
from sklearn.compose import ColumnTransformer
from sklearn.dummy import DummyClassifier
from sklearn.ensemble import HistGradientBoostingClassifier
from sklearn.inspection import permutation_importance
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import (average_precision_score, brier_score_loss, confusion_matrix,
                             precision_recall_curve, precision_score, recall_score, roc_auc_score)
from sklearn.model_selection import GridSearchCV, StratifiedKFold, cross_val_predict, train_test_split
from sklearn.pipeline import Pipeline
from sklearn.preprocessing import FunctionTransformer, OneHotEncoder, OrdinalEncoder
from sklearn.tree import DecisionTreeClassifier

from scripts.atributos import CATEGORICAS, COMORBIDADES, ENTRADAS, IDADES, SINAIS, categorizar
from scripts.perfil_base import NORDESTE

RAIZ = Path(__file__).resolve().parents[1]
DOCS = RAIZ / "docs"
RECURSOS = RAIZ / "backend/src/main/resources/modelo"
CONTROLE = ["NU_NOTIFIC", "SG_UF_NOT", "HOSPITAL", "UTI", "DT_INTERNA", "DT_ENTUTI",
            "DT_NOTIFIC", "DT_SIN_PRI"]
SEMENTE = 42
SENSIBILIDADE_ALVO = 0.90   # o limiar de alerta deixa fora no máximo 10% das UTIs no treino (validação cruzada)
PRECISAO_ALTA = 0.50        # a faixa alta começa onde ao menos metade dos alertas acertou
GRADE_LOGISTICA = {"classificador__C": [0.01, 0.03, 0.1, 0.3, 1, 3, 10]}
GRADE_ARVORE = {"classificador__max_depth": [3, 5, 7], "classificador__min_samples_leaf": [30, 60, 120]}


def gravar(destino, conteudo):
    destino.write_text(json.dumps(conteudo, indent=2, ensure_ascii=False, allow_nan=False) + "\n", encoding="utf-8")


def extrair(caminho, ano):
    colunas = pd.read_csv(caminho, sep=";", nrows=0).columns.tolist()
    blocos = pd.read_csv(caminho, sep=";", dtype=str, usecols=CONTROLE + ENTRADAS, chunksize=30000)
    dados = pd.concat([b[b.SG_UF_NOT.isin(NORDESTE)] for b in blocos], ignore_index=True)
    fluxo = {"Notificações no Nordeste": len(dados)}
    faltantes = {c: round(100 * dados[c].isna().mean(), 3) for c in CONTROLE + ENTRADAS}

    def filtrar(regra, titulo):
        nonlocal dados
        dados = dados.loc[regra].copy()
        fluxo[titulo] = len(dados)

    filtrar(dados.NU_NOTIFIC.notna() & ~dados.NU_NOTIFIC.duplicated(keep=False), "Identificador único e presente")
    filtrar(dados.HOSPITAL.eq("1"), "Hospitalização confirmada")
    filtrar(dados.UTI.isin(["1", "2"]), "Alvo conhecido")
    for c in ["DT_INTERNA", "DT_SIN_PRI", "DT_NOTIFIC", "DT_ENTUTI"]:
        dados[c] = pd.to_datetime(dados[c], errors="coerce", utc=True, format="ISO8601")
    filtrar(dados.DT_INTERNA.dt.year.eq(ano), f"Admissão em {ano}")
    filtrar((dados.DT_SIN_PRI <= dados.DT_NOTIFIC) & (dados.DT_NOTIFIC <= dados.DT_INTERNA),
            "Sintomas e notificação até a admissão")
    incoerente = (dados.UTI.eq("2") & dados.DT_ENTUTI.notna()) | \
                 (dados.UTI.eq("1") & dados.DT_ENTUTI.notna() & (dados.DT_ENTUTI < dados.DT_INTERNA))
    filtrar(~incoerente, "Cronologia da UTI coerente")
    idade = pd.to_numeric(dados.NU_IDADE_N, errors="coerce")
    limite = dados.TP_IDADE.map({"1": 30, "2": 11, "3": 150})
    filtrar(idade.between(0, limite) & idade.mod(1).eq(0), "Idade válida e unidade conhecida")
    sintomas = dados[list(SINAIS)].fillna("9")
    filtrar(sintomas.isin(["1", "2", "9"]).all(axis=1) & sintomas.isin(["1", "2"]).any(axis=1),
            "Sinais válidos e ao menos um conhecido")
    filtrar(dados[list(COMORBIDADES)].fillna("9").isin(["1", "2", "9"]).all(axis=1), "Comorbidades com código válido")
    ignorado = {c: round(100 * dados[c].fillna("9").eq("9").mean(), 3) for c in CATEGORICAS}
    gravar(DOCS / "qualidade.json", {
        "registros_apos_cada_regra": fluxo,
        "percentual_em_branco_antes_nordeste": faltantes,
        "percentual_em_branco_apos": {c: round(100 * dados[c].isna().mean(), 3) for c in faltantes},
        "percentual_ignorado_ou_vazio_apos": ignorado})
    regras = {
        "UTI": "Rótulo da resposta: precisou de UTI durante a internação.",
        "NU_NOTIFIC": "Identificador usado apenas para deduplicação.",
        "DT_ENTUTI": "Usada só para verificar a cronologia da UTI; não é atributo.",
        "DT_SAIDUTI": "Só existe após o desfecho.", "EVOLUCAO": "Resultado da internação.",
        "DT_EVOLUCA": "Data do desfecho clínico.", "DT_ENCERRA": "Encerramento da investigação.",
        "SUPORT_VEN": "Suporte ventilatório pode iniciar após a admissão.",
        "CLASSI_FIN": "Classificação final retrospectiva.",
        "CRITERIO": "Critério de confirmação retrospectiva.",
        "DT_NASC": "Identificador indireto; idade agrupada basta.",
        "SG_UF_NOT": "Recorte do Nordeste. Não é atributo: o estado refletiria práticas e oferta locais.",
    }
    linhas = ["campo\tuso_ou_motivo"]
    for c in colunas:
        motivo = regras.get(c)
        if not motivo:
            if c in ENTRADAS:
                motivo = "Entrada do pipeline."
            elif c in CONTROLE:
                motivo = "Seleção da coorte ou verificação de cronologia."
            else:
                motivo = "Fora do conjunto de idade, sinais e comorbidades registrados na admissão."
        linhas.append(f"{c}\t{motivo}")
    (DOCS / "destino-colunas.tsv").write_text("\n".join(linhas) + "\n", encoding="utf-8")
    return dados[ENTRADAS], dados.UTI.eq("1").astype(int), fluxo


def pipeline(classificador):
    prep = ColumnTransformer([("categorias", OneHotEncoder(handle_unknown="ignore"), ["idade", *CATEGORICAS])])
    return Pipeline([("dominio", FunctionTransformer(categorizar)), ("preparo", prep), ("classificador", classificador)])


def pipeline_boosting():
    colunas = ["idade", *CATEGORICAS]
    prep = ColumnTransformer([("categorias", OrdinalEncoder(handle_unknown="use_encoded_value", unknown_value=-1), colunas)])
    clf = HistGradientBoostingClassifier(max_iter=200, learning_rate=0.05, max_depth=4,
                                         categorical_features=list(range(len(colunas))), random_state=SEMENTE)
    return Pipeline([("dominio", FunctionTransformer(categorizar)), ("preparo", prep), ("classificador", clf)])


def ap_por_dobra(modelo, x, y, cv):
    p = cross_val_predict(modelo, x, y, cv=cv, method="predict_proba")[:, 1]
    return float(np.mean([average_precision_score(y.iloc[i], p[i]) for _, i in cv.split(x, y)])), p


def tabela_erros(grupo, rotulos, y, prob, classes):
    linhas = []
    for valor, rotulo in rotulos.items():
        m = (grupo == valor).to_numpy()
        n, pos = int(m.sum()), int(y[m].sum())
        alertas = int(classes[m].sum())
        acertos = int((classes[m] & (y[m] == 1)).sum())
        linhas.append({"grupo": rotulo, "n": n, "positivos": pos,
                       "sensibilidade": round(acertos / pos, 3) if pos else None,
                       "alertas": alertas, "precisao": round(acertos / alertas, 3) if alertas else None,
                       "taxa_observada": round(pos / n, 3) if n else None})
    return linhas


def treinar(caminho, ano):
    DOCS.mkdir(exist_ok=True)
    RECURSOS.mkdir(parents=True, exist_ok=True)
    x, y, fluxo = extrair(caminho, ano)
    xt, xv, yt, yv = train_test_split(x, y, test_size=.2, random_state=SEMENTE, stratify=y)
    cv = StratifiedKFold(n_splits=5, shuffle=True, random_state=SEMENTE)

    # 1. Comparação: referência, regressão logística e árvore (com busca de hiperparâmetros) e boosting.
    busca_log = GridSearchCV(pipeline(LogisticRegression(max_iter=2000)), GRADE_LOGISTICA,
                             scoring="average_precision", cv=cv).fit(xt, yt)
    busca_arv = GridSearchCV(pipeline(DecisionTreeClassifier(random_state=SEMENTE)), GRADE_ARVORE,
                             scoring="average_precision", cv=cv).fit(xt, yt)
    padrao = ap_por_dobra(pipeline(LogisticRegression(max_iter=2000)), xt, yt, cv)[0]
    candidatos = {
        "Referência": pipeline(DummyClassifier(strategy="prior")),
        "Regressão logística": busca_log.best_estimator_,
        "Árvore de decisão": busca_arv.best_estimator_,
        "Gradient boosting": pipeline_boosting(),
        "Regressão logística com pesos balanceados": pipeline(LogisticRegression(max_iter=2000, C=busca_log.best_params_["classificador__C"], class_weight="balanced")),
    }
    resultados = {nome: ap_por_dobra(pipe, xt, yt, cv) for nome, pipe in candidatos.items()}
    ap_cv = {nome: r[0] for nome, r in resultados.items()}
    # A regressão logística é reproduzida exatamente no Java; só a trocamos por um modelo claramente melhor.
    melhor_nao_exportavel = max(ap_cv["Árvore de decisão"], ap_cv["Gradient boosting"])
    assert ap_cv["Regressão logística"] >= melhor_nao_exportavel - 0.02, "Reavalie a escolha do modelo."
    nome = "Regressão logística"
    modelo, prob = candidatos[nome], resultados[nome][1]

    # 2. Limiar e faixas, escolhidos só com as predições fora da dobra do treino.
    prec, rec, cortes = precision_recall_curve(yt, prob)
    limiar = float(cortes[np.where(rec[:-1] >= SENSIBILIDADE_ALVO)[0][-1]])
    candidatos_alto = np.where((prec[:-1] >= PRECISAO_ALTA) & (cortes > limiar))[0]
    alto = float(cortes[candidatos_alto[0]]) if len(candidatos_alto) else float(np.quantile(prob[prob >= limiar], .75))

    # 3. Teste final, usado uma única vez.
    modelo.fit(xt, yt)
    teste = modelo.predict_proba(xv)[:, 1]
    classes = teste >= limiar
    tn, fp, fn, tp = confusion_matrix(yv, classes, labels=[0, 1]).ravel().tolist()
    faixa = np.where(teste >= alto, "Alto", np.where(teste >= limiar, "Médio", "Baixo"))
    faixas = {f: {"n": int((faixa == f).sum()), "uti": int(yv[faixa == f].sum()),
                  "taxa_uti": round(float(yv[faixa == f].mean()), 4) if (faixa == f).any() else None}
              for f in ["Baixo", "Médio", "Alto"]}
    quantis = pd.qcut(pd.Series(teste), 5, labels=False, duplicates="drop")
    calibracao = [{"grupo": int(q) + 1, "n": int((quantis == q).sum()),
                   "probabilidade_media": round(float(teste[quantis == q].mean()), 4),
                   "taxa_observada": round(float(yv.to_numpy()[quantis == q].mean()), 4)}
                  for q in sorted(quantis.unique())]

    # 4. Explicabilidade global (permutação no teste) e análise de erros.
    agrupado = categorizar(xv)
    importancia = permutation_importance(modelo[1:], agrupado, yv, scoring="average_precision",
                                         n_repeats=10, random_state=SEMENTE)
    y_np = yv.to_numpy()
    idade_g = agrupado["idade"]
    n_sinais = (agrupado[list(SINAIS)] != "9").sum(axis=1)
    n_comorb = (agrupado[list(COMORBIDADES)] == "1").sum(axis=1)
    erros = {
        "por_faixa_etaria": tabela_erros(idade_g, {str(i): nome_i for i, nome_i in enumerate(IDADES)}, y_np, teste, classes),
        "por_saturacao": tabela_erros(agrupado["SATURACAO"], {"1": "Saturação abaixo de 95%: sim", "2": "Saturação abaixo de 95%: não", "9": "Saturação abaixo de 95%: ignorada"}, y_np, teste, classes),
        "por_sinais_conhecidos": tabela_erros(n_sinais.clip(upper=5), {1: "1 sinal conhecido", 2: "2 sinais conhecidos", 3: "3 sinais conhecidos", 4: "4 sinais conhecidos", 5: "5 ou 6 sinais conhecidos"}, y_np, teste, classes),
        "por_comorbidades_sim": tabela_erros(n_comorb.clip(upper=2), {0: "Nenhuma comorbidade marcada 'sim'", 1: "1 comorbidade 'sim'", 2: "2 ou mais comorbidades 'sim'"}, y_np, teste, classes),
    }
    linhas_md = ["# Análise de erros", "",
                 f"Gerada por `scripts/treinar.py` no conjunto de teste ({len(yv)} notificações, {int(yv.sum())} com UTI). "
                 f"Limiar de alerta {limiar:.4f}. Sensibilidade é a fração das UTIs que receberam alerta; precisão é a fração dos alertas que corresponderam a uma UTI.", ""]
    titulos = {"por_faixa_etaria": "Por faixa etária", "por_saturacao": "Por saturação de O₂",
               "por_sinais_conhecidos": "Por quantidade de sinais conhecidos", "por_comorbidades_sim": "Por comorbidades marcadas 'sim'"}
    fmt = lambda v: "—" if v is None else f"{100 * v:.1f}%"
    for chave, titulo in titulos.items():
        linhas_md += [f"## {titulo}", "", "| Grupo | Casos | UTI | Taxa de UTI | Sensibilidade | Alertas | Precisão |", "|---|---:|---:|---:|---:|---:|---:|"]
        for l in erros[chave]:
            linhas_md.append(f"| {l['grupo']} | {l['n']} | {l['positivos']} | {fmt(l['taxa_observada'])} | {fmt(l['sensibilidade'])} | {l['alertas']} | {fmt(l['precisao'])} |")
        linhas_md.append("")
    (DOCS / "analise-erros.md").write_text("\n".join(linhas_md), encoding="utf-8")

    # 5. Exportação exata da regressão logística para o Java.
    codificador = modelo.named_steps["preparo"].named_transformers_["categorias"]
    clf = modelo.named_steps["classificador"]
    pesos, k = {}, 0
    for campo, categorias in zip(["idade", *CATEGORICAS], codificador.categories_):
        pesos[campo] = {}
        for categoria in categorias:
            pesos[campo][str(categoria)] = float(clf.coef_[0][k])
            k += 1
    assert k == clf.coef_.shape[1]
    coeficientes = {"intercepto": float(clf.intercept_[0]), "pesos": pesos}
    manual = np.array([1 / (1 + np.exp(-(coeficientes["intercepto"] + sum(
        pesos[c].get(str(v), 0.0) for c, v in linha.items())))) for linha in agrupado.to_dict("records")])
    assert np.allclose(manual, teste, atol=1e-9), "A fórmula exportada difere do Pipeline."

    with caminho.open("rb") as arquivo:
        origem = hashlib.file_digest(arquivo, "sha256").hexdigest()
    versao = "uti-" + hashlib.sha256(json.dumps([origem, coeficientes, limiar, alto]).encode()).hexdigest()[:12]
    ap_teste = float(average_precision_score(yv, teste))
    meta = {"versao": versao, "treino": datetime.now(timezone.utc).isoformat(), "arquivo": caminho.name,
            "sha256": origem, "ano_admissao": ano, "modelo": nome, "coorte": fluxo,
            "n_treino": len(xt), "n_teste": len(xv), "positivos_treino": int(yt.sum()), "positivos_teste": int(yv.sum()),
            "ap_cv": ap_cv, "melhor_C": busca_log.best_params_["classificador__C"],
            "ap_cv_C_padrao": padrao, "arvore_hiperparametros": busca_arv.best_params_,
            "grade_logistica": {str(c): float(s) for c, s in zip(GRADE_LOGISTICA["classificador__C"], busca_log.cv_results_["mean_test_score"])},
            "limiar": limiar, "alto": alto, "sensibilidade_alvo_treino": SENSIBILIDADE_ALVO, "precisao_alta_treino": PRECISAO_ALTA,
            "idades": IDADES, "sinais": SINAIS, "comorbidades": COMORBIDADES,
            "ordem": list(SINAIS), "ordem_comorbidades": list(COMORBIDADES),
            "dominio_sinais": {"1": "Sim", "2": "Não", "9": "Ignorado"},
            "importancia_ap": dict(zip(agrupado.columns, importancia.importances_mean.tolist())),
            "referencia": dict(categorizar(xt).mode().iloc[0]),
            "faixas_teste": faixas, "calibracao_teste": calibracao,
            "teste": {"sensibilidade": recall_score(yv, classes), "precisao": precision_score(yv, classes, zero_division=0),
                      "ap": ap_teste, "prevalencia": float(yv.mean()), "roc_auc": roc_auc_score(yv, teste),
                      "brier": brier_score_loss(yv, teste), "vn": tn, "fp": fp, "fn": fn, "vp": tp}}
    gravar(RECURSOS / "metadados.json", meta)
    gravar(RECURSOS / "coeficientes.json", coeficientes)
    campo = lambda desc: {"type": "string", "description": desc, "enum": ["1", "2", "9"]}
    gravar(DOCS / "esquema-entrada.json", {
        "$schema": "https://json-schema.org/draft/2020-12/schema",
        "title": "Ficha de admissão SRAG", "type": "object", "additionalProperties": False,
        "required": ["idade", "sinais", "comorbidades"], "properties": {
            "idade": {"type": "integer", "minimum": 0, "maximum": len(IDADES) - 1,
                      "description": "Faixas em ordem: " + ", ".join(IDADES)},
            "sinais": {"type": "object", "additionalProperties": False, "required": list(SINAIS),
                       "properties": {c: campo(d) for c, d in SINAIS.items()},
                       "anyOf": [{"properties": {c: {"enum": ["1", "2"]}}} for c in SINAIS]},
            "comorbidades": {"type": "object", "additionalProperties": False, "required": list(COMORBIDADES),
                             "properties": {c: campo(d) for c, d in COMORBIDADES.items()}}}})
    pasta = RAIZ / "modelo"
    pasta.mkdir(exist_ok=True)
    joblib.dump(modelo, pasta / "pipeline.joblib", compress=3)
    print(json.dumps(meta, indent=2, ensure_ascii=False))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("csv", type=Path)
    parser.add_argument("--ano", type=int, default=2026, help="ano da internação (padrão: 2026)")
    args = parser.parse_args()
    treinar(args.csv, args.ano)
