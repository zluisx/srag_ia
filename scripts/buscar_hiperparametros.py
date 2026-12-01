"""Busca de hiperparametros (IA-9), sem substituir o modelo entregue.

Uso (na raiz do projeto): python -I scripts/buscar_hiperparametros.py data/INFLUD25-23-11-2026.csv

A busca usa SOMENTE o conjunto de treino (mesma divisao e mesmas dobras de scripts/treinar.py).
O teste e avaliado uma unica vez, ao final, so como informacao. Nada em modelo/ nem em
backend/src/main/resources/modelo/ e escrito: as saidas sao docs/busca-hiperparametros.{json,md}.
"""
import argparse
import json
import platform
import sys
import tempfile
import time
from datetime import datetime, timezone
from pathlib import Path

RAIZ = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(RAIZ))

import numpy as np  # noqa: E402
import pandas as pd  # noqa: E402
import sklearn  # noqa: E402
from sklearn.base import clone  # noqa: E402
from sklearn.compose import ColumnTransformer  # noqa: E402
from sklearn.linear_model import LogisticRegression  # noqa: E402
from sklearn.metrics import average_precision_score, roc_auc_score  # noqa: E402
from sklearn.model_selection import GridSearchCV, StratifiedKFold, train_test_split  # noqa: E402
from sklearn.pipeline import Pipeline  # noqa: E402
from sklearn.preprocessing import FunctionTransformer, OneHotEncoder  # noqa: E402
from sklearn.tree import DecisionTreeClassifier  # noqa: E402

import scripts.treinar as treino  # noqa: E402
from scripts.atributos import SINAIS, categorizar  # noqa: E402

SEMENTE = treino.SEMENTE
DOBRAS = 5
ESPACOS = {
    "Regressão logística": {
        "classificador__C": [0.001, 0.01, 0.03, 0.1, 0.3, 1.0, 3.0, 10.0, 100.0],
        "classificador__class_weight": [None, "balanced"],
    },
    "Árvore de decisão": {
        "classificador__max_depth": [2, 3, 4, 5, 6, 8, 10, None],
        "classificador__min_samples_leaf": [20, 60, 120, 250, 500],
        "classificador__ccp_alpha": [0.0, 0.0001, 0.0005, 0.001, 0.002],
    },
}
ENTREGUE = {
    "Regressão logística": LogisticRegression(max_iter=500),
    "Árvore de decisão": DecisionTreeClassifier(max_depth=5, min_samples_leaf=60, random_state=SEMENTE),
}
BASE = {
    "Regressão logística": LogisticRegression(penalty="l2", solver="lbfgs", max_iter=2000),
    "Árvore de decisão": DecisionTreeClassifier(random_state=SEMENTE),
}


def pipeline(clf):
    from scripts.atributos import IDADES  # noqa: F401  (apenas garante a mesma origem do dominio)
    prep = ColumnTransformer([("categorias", OneHotEncoder(handle_unknown="ignore"), ["idade", *SINAIS])])
    return Pipeline([("dominio", FunctionTransformer(categorizar)), ("preparo", prep), ("classificador", clf)])


def ap_por_dobra(pipe, x, y, cv):
    """AP de cada dobra de validacao, igual ao calculo do treino (ajusta em 4/5, avalia em 1/5)."""
    saida = []
    for i_tr, i_va in cv.split(x, y):
        m = clone(pipe).fit(x.iloc[i_tr], y.iloc[i_tr])
        saida.append(float(average_precision_score(y.iloc[i_va], m.predict_proba(x.iloc[i_va])[:, 1])))
    return saida


def fmt_params(p):
    return {k.split("__")[1]: v for k, v in p.items()}


def main(csv):
    inicio = time.time()
    # extrair() grava docs/qualidade.json e docs/destino-colunas.tsv: redireciona para pasta temporaria
    # para nao tocar nos documentos entregues.
    meta = json.loads((RAIZ / "backend/src/main/resources/modelo/metadados.json").read_text(encoding="utf-8"))
    with tempfile.TemporaryDirectory() as tmp:
        docs = treino.DOCS
        try:
            treino.DOCS = Path(tmp)
            x, y, _ = treino.extrair(csv, meta.get("alvo", "posterior"))
        finally:
            treino.DOCS = docs
    xt, xv, yt, yv = train_test_split(x, y, test_size=.2, random_state=SEMENTE, stratify=y)
    cv = StratifiedKFold(n_splits=DOBRAS, shuffle=True, random_state=SEMENTE)


    resultado = {"n_treino": len(xt), "n_teste": len(xv), "positivos_treino": int(yt.sum()),
                 "positivos_teste": int(yv.sum()), "modelo_entregue": meta["modelo"],
                 "versao_entregue": meta["versao"], "ap_cv_entregue_metadados": meta["ap_cv"],
                 "n_treino_metadados": meta["n_treino"], "candidatos": {}}
    ajustados = {}
    for nome, espaco in ESPACOS.items():
        pipe = pipeline(BASE[nome])
        gs = GridSearchCV(pipe, espaco, scoring="average_precision", cv=cv, n_jobs=-1, refit=False)
        gs.fit(xt, yt)
        r = gs.cv_results_
        folds = np.array([r[f"split{k}_test_score"] for k in range(DOBRAS)]).T  # combos x dobras
        melhor = int(np.argmax(r["mean_test_score"]))
        # entregue, mesmas dobras
        ent = ap_por_dobra(pipeline(ENTREGUE[nome]), xt, yt, cv)
        mel = folds[melhor].tolist()
        dif = np.array(mel) - np.array(ent)
        ranking = sorted(range(len(folds)), key=lambda i: -r["mean_test_score"][i])[:5]
        resultado["candidatos"][nome] = {
            "espaco": {k.split("__")[1]: ["None" if v is None else v for v in vs] for k, vs in espaco.items()},
            "combinacoes": len(folds),
            "melhores_parametros": {k: ("None" if v is None else v) for k, v in fmt_params(r["params"][melhor]).items()},
            "ap_media": float(folds[melhor].mean()), "ap_dp": float(folds[melhor].std(ddof=1)),
            "ap_por_dobra": mel,
            "entregue_ap_media": float(np.mean(ent)), "entregue_ap_dp": float(np.std(ent, ddof=1)),
            "entregue_ap_por_dobra": ent,
            "ganho_medio": float(dif.mean()), "ganho_dp_pareado": float(dif.std(ddof=1)),
            "dobras_melhor_que_entregue": int((dif > 0).sum()),
            "top5": [{"parametros": {k: ("None" if v is None else v) for k, v in fmt_params(r["params"][i]).items()},
                      "ap_media": float(folds[i].mean()), "ap_dp": float(folds[i].std(ddof=1))} for i in ranking],
            "ap_media_pior_combinacao": float(folds.mean(axis=1).min()),
        }
        ajustados[nome] = clone(pipe).set_params(**r["params"][melhor])
    ent_total = {n: float(np.mean(v["entregue_ap_por_dobra"])) for n, v in resultado["candidatos"].items()}
    resultado["diferenca_entre_modelos_entregues"] = (lambda a, b: {
        "ap_dobras_logistica": a, "ap_dobras_arvore": b,
        "diferenca_media": float(np.mean(np.array(a) - np.array(b))),
        "diferenca_dp_pareado": float(np.std(np.array(a) - np.array(b), ddof=1)),
        "dobras_logistica_melhor": int((np.array(a) > np.array(b)).sum())})(
        resultado["candidatos"]["Regressão logística"]["entregue_ap_por_dobra"],
        resultado["candidatos"]["Árvore de decisão"]["entregue_ap_por_dobra"])
    resultado["ap_media_entregues"] = ent_total

    # Teste: UMA vez, so informativo. O limiar nao e recalculado (treinar.py o calcula inline, sem funcao exposta).
    teste = {}
    for nome in ESPACOS:
        for rotulo, pipe in (("entregue", pipeline(ENTREGUE[nome])), ("melhor_da_busca", ajustados[nome])):
            m = clone(pipe).fit(xt, yt)
            p = m.predict_proba(xv)[:, 1]
            teste[f"{nome} / {rotulo}"] = {"ap": float(average_precision_score(yv, p)),
                                           "roc_auc": float(roc_auc_score(yv, p))}
    resultado["teste_informativo"] = teste
    resultado["ambiente"] = {"data_utc": datetime.now(timezone.utc).isoformat(timespec="seconds"),
                             "python": platform.python_version(), "sklearn": sklearn.__version__,
                             "pandas": pd.__version__, "numpy": np.__version__, "so": platform.platform(),
                             "arquivo": csv.name, "semente": SEMENTE, "dobras": DOBRAS,
                             "duracao_s": round(time.time() - inicio, 1)}
    (RAIZ / "docs/busca-hiperparametros.json").write_text(
        json.dumps(resultado, indent=2, ensure_ascii=False, allow_nan=False) + "\n", encoding="utf-8")
    (RAIZ / "docs/busca-hiperparametros.md").write_text(relatorio(resultado), encoding="utf-8")
    print(f"ok em {resultado['ambiente']['duracao_s']} s")


def f(v, n=4):
    return f"{v:.{n}f}".replace(".", ",")


def relatorio(r):
    a = r["ambiente"]
    L = []
    L.append("# Busca de hiperparâmetros (IA-9)\n")
    L.append(f"Gerado por `scripts/buscar_hiperparametros.py` em {a['data_utc']} (UTC). "
             "Este documento é produzido pelo próprio script: todos os números abaixo vêm dessa execução.\n")
    L.append("## Objetivo e salvaguardas\n")
    L.append("- Verificar se ajustar hiperparâmetros melhora a configuração entregue, sem trocá-la.")
    L.append("- A busca usa **somente o conjunto de treino**, com a mesma divisão (`test_size=0,2`, semente "
             f"{a['semente']}, estratificada) e as mesmas {a['dobras']} dobras estratificadas do treino oficial.")
    L.append("- Métrica de seleção: `average_precision` (a mesma do treino). O pipeline é o mesmo "
             "(categorização, `OneHotEncoder` e classificador).")
    L.append("- O conjunto de teste não participa da busca. Foi avaliado uma única vez ao final, apenas como informação.")
    L.append("- Nenhum artefato entregue (`modelo/pipeline.joblib`, `backend/src/main/resources/modelo/*`) foi alterado.\n")
    L.append(f"Base: {r['n_treino']} registros de treino ({r['positivos_treino']} positivos) e "
             f"{r['n_teste']} de teste ({r['positivos_teste']} positivos). Arquivo: `{a['arquivo']}`. "
             f"Modelo entregue: {r['modelo_entregue']} (versão `{r['versao_entregue']}`).\n")
    L.append("## Espaço de busca\n")
    L.append("| Modelo | Parâmetro | Valores |\n|---|---|---|")
    for nome, c in r["candidatos"].items():
        for k, vs in c["espaco"].items():
            L.append(f"| {nome} | `{k}` | {', '.join(str(v) for v in vs)} |")
    L.append("")
    L.append("Fixos: regressão logística com `penalty=l2`, solver `lbfgs`, `max_iter=2000`; árvore com "
             f"`random_state={a['semente']}`.\n")
    for nome, c in r["candidatos"].items():
        L.append(f"- {nome}: {c['combinacoes']} combinações x {a['dobras']} dobras.")
    L.append("\n## Resultado da busca (validação cruzada no treino)\n")
    L.append("| Modelo | Melhores parâmetros | AP média | DP entre dobras | Entregue: AP média | Entregue: DP | Ganho médio | DP do ganho pareado | Dobras melhores |")
    L.append("|---|---|---|---|---|---|---|---|---|")
    for nome, c in r["candidatos"].items():
        L.append(f"| {nome} | `{json.dumps(c['melhores_parametros'], ensure_ascii=False)}` | {f(c['ap_media'])} | "
                 f"{f(c['ap_dp'])} | {f(c['entregue_ap_media'])} | {f(c['entregue_ap_dp'])} | "
                 f"{f(c['ganho_medio'])} | {f(c['ganho_dp_pareado'])} | {c['dobras_melhor_que_entregue']} de {a['dobras']} |")
    L.append("")
    L.append("Configuração entregue: regressão logística com `LogisticRegression(max_iter=500)` (padrões do scikit-learn, C=1, sem pesos) "
             "e árvore com `max_depth=5, min_samples_leaf=60`. O ganho é a AP do melhor candidato menos a da configuração entregue, "
             "dobra a dobra, nas mesmas dobras.\n")
    L.append("### AP por dobra\n")
    L.append("| Modelo | Configuração | " + " | ".join(f"Dobra {i+1}" for i in range(a["dobras"])) + " |")
    L.append("|---|---|" + "---|" * a["dobras"])
    for nome, c in r["candidatos"].items():
        L.append(f"| {nome} | entregue | " + " | ".join(f(v) for v in c["entregue_ap_por_dobra"]) + " |")
        L.append(f"| {nome} | melhor da busca | " + " | ".join(f(v) for v in c["ap_por_dobra"]) + " |")
    L.append("\n### Cinco melhores combinações de cada espaço\n")
    for nome, c in r["candidatos"].items():
        L.append(f"**{nome}** (pior combinação do espaço: AP média {f(c['ap_media_pior_combinacao'])})\n")
        L.append("| Parâmetros | AP média | DP |\n|---|---|---|")
        for t in c["top5"]:
            L.append(f"| `{json.dumps(t['parametros'], ensure_ascii=False)}` | {f(t['ap_media'])} | {f(t['ap_dp'])} |")
        L.append("")
    d = r["diferenca_entre_modelos_entregues"]
    L.append("## Variância da diferença entre logística e árvore (modelos entregues)\n")
    L.append("| Modelo | " + " | ".join(f"Dobra {i+1}" for i in range(a["dobras"])) + " | Média | DP |")
    L.append("|---|" + "---|" * (a["dobras"] + 2))
    for nome, chave in (("Regressão logística", "ap_dobras_logistica"), ("Árvore de decisão", "ap_dobras_arvore")):
        v = d[chave]
        L.append(f"| {nome} | " + " | ".join(f(x) for x in v) + f" | {f(np.mean(v))} | {f(np.std(v, ddof=1))} |")
    L.append(f"\nDiferença pareada (logística menos árvore): média {f(d['diferenca_media'])}, desvio padrão entre dobras "
             f"{f(d['diferenca_dp_pareado'])}; a logística foi melhor em {d['dobras_logistica_melhor']} de {a['dobras']} dobras. "
             "Com cinco dobras o desvio é uma estimativa grosseira, e as dobras compartilham dados de treino, "
             "então o desvio subestima a incerteza real.\n")
    L.append("## Avaliação única no teste (apenas informativa)\n")
    L.append("Não foi usada para escolher nada. O limiar de decisão **não foi recalculado**: `scripts/treinar.py` o calcula "
             "dentro de `treinar()`, sem função exposta, e o script não o edita. Por isso só métricas independentes de limiar são reportadas.\n")
    L.append("| Modelo / configuração | AP no teste | ROC AUC no teste |\n|---|---|---|")
    for k, v in r["teste_informativo"].items():
        L.append(f"| {k} | {f(v['ap'])} | {f(v['roc_auc'])} |")
    L.append("")
    L.append("## Conclusão\n")
    for nome, c in r["candidatos"].items():
        g, dp, dpp = c["ganho_medio"], c["entregue_ap_dp"], c["ganho_dp_pareado"]
        if g <= 0:
            txt = "a busca não encontrou nada melhor que a configuração entregue."
        elif g < dp and g < dpp:
            txt = (f"o ganho médio de {f(g)} é menor que o desvio padrão da AP entre dobras ({f(dp)}) e que o desvio do ganho pareado "
                   f"({f(dpp)}): está dentro do ruído. A configuração entregue permanece.")
        elif g < max(dp, dpp):
            txt = (f"o ganho médio de {f(g)} fica abaixo de pelo menos um dos desvios de referência (AP entre dobras {f(dp)}; ganho pareado {f(dpp)}). "
                   "É indício fraco, não conclusivo. A configuração entregue permanece; a troca é decisão da equipe.")
        else:
            txt = (f"o ganho médio de {f(g)} supera os desvios de referência (AP entre dobras {f(dp)}; ganho pareado {f(dpp)}). "
                   "É relevante para a equipe avaliar; este documento recomenda considerar a troca, mas ela não foi feita, pois muda "
                   "todas as métricas, o limiar e os documentos.")
        L.append(f"- **{nome}**: {txt}")
    L.append("")
    L.append("Em todos os casos o modelo entregue não foi substituído. Eventual troca é decisão da equipe e exigiria "
             "reexecutar `scripts/treinar.py` e atualizar model card, métricas e documentos.\n")
    L.append("## Reprodução e ambiente\n")
    L.append("```\n.venv\\Scripts\\python.exe -I scripts/buscar_hiperparametros.py data/INFLUD25-23-11-2026.csv\n```\n")
    L.append(f"- Data (UTC): {a['data_utc']}")
    L.append(f"- Duração: {a['duracao_s']} s")
    L.append(f"- Python {a['python']}, scikit-learn {a['sklearn']}, pandas {a['pandas']}, numpy {a['numpy']}")
    L.append(f"- Sistema: {a['so']}")
    L.append("- A extração reutiliza `scripts.treinar.extrair`, com a pasta de documentos redirecionada para um diretório temporário, "
             "de modo que `docs/qualidade.json` e `docs/destino-colunas.tsv` não são regravados.")
    return "\n".join(L) + "\n"


if __name__ == "__main__":
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("csv", type=Path)
    main(ap.parse_args().csv)
