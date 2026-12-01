"""Análise de erros do modelo entregue (IA-8), somente com agregados.

Uso (na raiz do projeto, sem alterar artefatos entregues):
    python -m scripts.analisar_erros data/INFLUD25-23-11-2026.csv --saida tabelas.md

Reproduz a divisão de scripts/treinar.py (mesma extração, mesma semente, mesmos
parâmetros de train_test_split), carrega modelo/pipeline.joblib (artefato do projeto,
origem confiável), aplica o limiar e as faixas de metadados.json e imprime tabelas em
Markdown. Não imprime linhas de pacientes. Não grava nada em docs/ nem em modelo/:
a extração de treinar.py grava qualidade.json e destino-colunas.tsv em DOCS, que aqui
é redirecionado a uma pasta temporária.
"""
import argparse
import json
import tempfile
from pathlib import Path

import joblib
import numpy as np
import pandas as pd
from sklearn.metrics import brier_score_loss, confusion_matrix
from sklearn.model_selection import train_test_split

from scripts import treinar as T
from scripts.atributos import IDADES, SINAIS, categorizar

RAIZ = Path(__file__).resolve().parents[1]
META = RAIZ / "backend/src/main/resources/modelo/metadados.json"
B = 1000          # reamostragens bootstrap
SEMENTE_BOOT = 42
MIN_N = 20


def metricas(y, c):
    tp = (y & c).sum(-1)
    fn = (y & ~c).sum(-1)
    fp = (~y & c).sum(-1)
    with np.errstate(invalid="ignore", divide="ignore"):
        return tp / (tp + fn), tp / (tp + fp)


def ic(y, c, alvo):
    """Intervalo percentil de 95% por bootstrap (semente fixa). alvo: 0 sens, 1 prec, 2 taxa observada."""
    n = len(y)
    if n == 0:
        return np.nan, np.nan
    idx = np.random.default_rng(SEMENTE_BOOT).integers(0, n, size=(B, n))
    yy, cc = y[idx], c[idx]
    v = yy.mean(-1) if alvo == 2 else metricas(yy, cc)[alvo]
    v = v[~np.isnan(v)]
    if len(v) < B * .5:
        return np.nan, np.nan
    return np.percentile(v, 2.5), np.percentile(v, 97.5)


def pct(x, d=1):
    return "n/d" if x is None or np.isnan(x) else f"{100 * x:.{d}f}%".replace(".", ",")


def pic(v, lo, hi):
    return "n/d" if np.isnan(v) else f"{pct(v)} ({pct(lo, 0)} a {pct(hi, 0)})"


def aviso(n, pos=None):
    a = []
    if n < MIN_N:
        a.append("n<20 instável")
    if pos is not None and pos < MIN_N:
        a.append("positivos<20")
    return "; ".join(a)


def linha_recorte(rotulo, d):
    y, c = d.y.to_numpy(bool), d.c.to_numpy(bool)
    n, pos = len(d), int(y.sum())
    tp, fn = int((y & c).sum()), int((y & ~c).sum())
    fp, tn = int((~y & c).sum()), int((~y & ~c).sum())
    s = tp / pos if pos else np.nan
    p = tp / (tp + fp) if tp + fp else np.nan
    s_lo, s_hi = ic(y, c, 0)
    p_lo, p_hi = ic(y, c, 1)
    return [rotulo, n, pos, tp, fn, fp, tn, pic(s, s_lo, s_hi), pic(p, p_lo, p_hi), pct(c.mean(), 0),
            aviso(n, pos)]


CAB_REC = ["Recorte", "n", "Positivos", "VP", "FN", "FP", "VN", "Sensibilidade (IC95%)",
           "Precisão (IC95%)", "% alertados", "Aviso"]


def md(cab, linhas):
    out = ["| " + " | ".join(cab) + " |", "|" + "|".join("---" for _ in cab) + "|"]
    out += ["| " + " | ".join(str(x) for x in l) + " |" for l in linhas]
    return "\n".join(out)


def preparar(csv, alvo):
    antigo = T.DOCS
    with tempfile.TemporaryDirectory() as tmp:
        T.DOCS = Path(tmp)           # evita sobrescrever docs/qualidade.json e destino-colunas.tsv
        try:
            x, y, _ = T.extrair(csv, alvo)
        finally:
            T.DOCS = antigo
    # Mesma chamada de treinar.treinar: test_size=.2, semente T.SEMENTE, estratificada por y.
    _, xv, _, yv = train_test_split(x, y, test_size=.2, random_state=T.SEMENTE, stratify=y)
    return xv, yv


def main(csv, saida):
    meta = json.loads(META.read_text(encoding="utf-8"))
    xv, yv = preparar(csv, meta.get("alvo", "posterior"))
    modelo = joblib.load(RAIZ / "modelo/pipeline.joblib")
    p = modelo.predict_proba(xv)[:, 1]
    lim, alto = meta["limiar"], meta["alto"]
    c = p >= lim
    tn, fp, fn, tp = confusion_matrix(yv, c, labels=[0, 1]).ravel().tolist()
    obtido = {"vp": tp, "fn": fn, "fp": fp, "vn": tn}
    esperado = {k: meta["teste"][k] for k in obtido}
    if obtido != esperado or len(xv) != meta["n_teste"] or int(yv.sum()) != meta["positivos_teste"]:
        raise SystemExit(f"Matriz de confusão não reproduz o esperado: obtido {obtido}, esperado {esperado}")

    cat = categorizar(xv)
    d = cat.copy()
    d["y"] = yv.to_numpy().astype(bool)
    d["p"] = p
    d["c"] = c
    d["faixa"] = np.where(p >= alto, "Alto", np.where(c, "Médio", "Baixo"))
    d["idade_n"] = d["idade"].astype(int)
    d["faixa_etaria"] = d["idade_n"].map(dict(enumerate(IDADES)))
    sig = list(SINAIS)
    d["n_inf"] = (d[sig] != "9").sum(axis=1)
    d["n_sim"] = (d[sig] == "1").sum(axis=1)
    d["com_ign"] = (d[sig] == "9").any(axis=1)
    d["combo"] = d[sig].apply(lambda r: "".join(r), axis=1)

    partes = []
    out = partes.append
    out(f"Versão do modelo: {meta['versao']} (treinado em {meta['treino']}); limiar {lim:.6f}; faixa alta a partir de {alto:.6f}.")
    out(f"Teste: n={len(d)}, positivos={int(d.y.sum())}. Matriz reproduzida: VP={tp}, FN={fn}, FP={fp}, VN={tn}.")
    out(f"Alertas: {int(c.sum())} ({pct(c.mean())} do teste); verdadeiros entre alertas: {tp}; alertas por VP: {(tp + fp) / tp:.1f}.".replace(".", ",", 1) if False else
        f"Alertas: {int(c.sum())} ({pct(c.mean())} do teste); verdadeiros entre alertas: {tp}; alertas por verdadeiro positivo: {str(round((tp + fp) / tp, 1)).replace('.', ',')}.")

    out("\n#### Total e por faixa etária\n")
    linhas = [linha_recorte("Total", d)]
    for i, nome in enumerate(IDADES):
        linhas.append(linha_recorte(nome, d[d.idade_n == i]))
    out(md(CAB_REC, linhas))

    out("\n#### Por faixa de risco\n")
    cab = ["Faixa", "n", "Positivos", "VP", "FN", "FP", "Taxa observada de UTI (IC95%)", "Precisão da faixa", "% dos FN", "% dos FP", "Aviso"]
    linhas = []
    for f in ["Baixo", "Médio", "Alto"]:
        g = d[d.faixa == f]
        yy, cc = g.y.to_numpy(bool), g.c.to_numpy(bool)
        lo, hi = ic(yy, cc, 2)
        pos = int(yy.sum())
        prec = pct(pos / len(g)) if f != "Baixo" else "n/a (sem alerta)"
        linhas.append([f, len(g), pos, int((yy & cc).sum()), int((yy & ~cc).sum()), int((~yy & cc).sum()),
                       pic(yy.mean(), lo, hi), prec, pct(((yy & ~cc).sum()) / fn, 0), pct(((~yy & cc).sum()) / fp, 0),
                       aviso(len(g), pos)])
    out(md(cab, linhas))

    out("\n#### Faixa de risco dentro de cada faixa etária (positivos / n)\n")
    linhas = []
    for i, nome in enumerate(IDADES):
        g = d[d.idade_n == i]
        linhas.append([nome] + [f"{int(g[g.faixa == f].y.sum())} / {int((g.faixa == f).sum())}" for f in ["Baixo", "Médio", "Alto"]])
    out(md(["Faixa etária", "Baixo", "Médio", "Alto"], linhas))

    out("\n#### Por número de sinais informados (valor diferente de 9)\n")
    linhas = [linha_recorte(f"{k} sinais informados", d[d.n_inf == k]) for k in sorted(d.n_inf.unique())]
    out(md(CAB_REC, linhas))

    out("\n#### Por número de sinais presentes (valor 1)\n")
    linhas = [linha_recorte(f"{k} sinais presentes", d[d.n_sim == k]) for k in sorted(d.n_sim.unique())]
    out(md(CAB_REC, linhas))

    out("\n#### Dados ignorados (valor 9)\n")
    linhas = [linha_recorte("Algum sinal ignorado", d[d.com_ign]), linha_recorte("Nenhum sinal ignorado", d[~d.com_ign])]
    for s_, nome in SINAIS.items():
        linhas.append(linha_recorte(f"{nome} ignorado", d[d[s_] == "9"]))
    out(md(CAB_REC, linhas))

    out("\n#### Combinações de sinais mais frequentes (ordem: " + ", ".join(SINAIS) + "; 1=sim, 2=não, 9=ignorado)\n")
    top = d.combo.value_counts().head(15).index
    linhas = []
    for k in top:
        g = d[d.combo == k]
        r = linha_recorte(k, g)
        linhas.append(r[:9] + [pct(g.c.mean(), 0), f"{g.p.iloc[0]:.3f}".replace(".", ","), r[-1]])
    cab = CAB_REC[:9] + ["% alertados", "Prob. prevista (idade 60 a 79 incluída na média)", "Aviso"]
    # A probabilidade depende também da idade; mostra-se a média no recorte.
    linhas = []
    for k in top:
        g = d[d.combo == k]
        r = linha_recorte(k, g)
        linhas.append(r[:9] + [pct(g.c.mean(), 0), f"{g.p.mean():.3f}".replace(".", ","), r[-1]])
    cab = CAB_REC[:9] + ["% alertados", "Prob. média", "Aviso"]
    out(md(cab, linhas))
    cobertura = d.combo.isin(top).mean()
    out(f"\nAs 15 combinações acima cobrem {pct(cobertura, 0)} do teste ({d.combo.nunique()} combinações distintas de sinais no teste).")
    # concentração dos FN e FP nas combinações
    for nome, m in [("FN", d.y & ~d.c), ("FP", ~d.y & d.c)]:
        ct = d[m].combo.value_counts()
        out(f"{nome}: {int(m.sum())} casos em {ct.size} combinações; as 5 mais frequentes concentram {pct(ct.head(5).sum() / m.sum(), 0)}.")

    out("\n#### Calibração em 10 faixas de probabilidade (decis do escore no teste)\n")
    ordem = d.p.rank(method="first")
    try:
        bins = pd.qcut(d.p, 10, duplicates="drop")
    except ValueError:
        bins = pd.qcut(ordem, 10)
    linhas = []
    for i, (iv, g) in enumerate(d.groupby(bins, observed=True), 1):
        yy = g.y.to_numpy(bool)
        lo, hi = ic(yy, yy, 2)
        linhas.append([i, f"{g.p.min():.3f} a {g.p.max():.3f}".replace(".", ","), len(g), int(yy.sum()),
                       pct(g.p.mean(), 2), pic(yy.mean(), lo, hi), aviso(len(g), int(yy.sum()))])
    out(md(["Faixa", "Intervalo de prob.", "n", "Positivos", "Previsto (média)", "Observado (IC95%)", "Aviso"], linhas))
    out(f"\nFaixas efetivamente formadas: {len(linhas)} (empates nas probabilidades, que são discretas, podem reduzir o número).")
    br = brier_score_loss(d.y, d.p)
    br0 = brier_score_loss(d.y, np.full(len(d), d.y.mean()))
    out(f"Brier do modelo no teste: {br:.5f}; Brier de uma previsão constante igual à prevalência do teste ({pct(d.y.mean(), 2)}): {br0:.5f}; "
        f"Brier de metadados.json: {meta['teste']['brier']:.5f}. Média prevista: {pct(d.p.mean(), 2)}; taxa observada: {pct(d.y.mean(), 2)}.".replace(".", ",", 0))

    out("\n#### Perfil agregado de FN, VP, FP e VN\n")
    grupos = {"FN": d.y & ~d.c, "VP": d.y & d.c, "FP": ~d.y & d.c, "VN": ~d.y & ~d.c}
    cab = ["Grupo", "n", "Prob. mediana", "Prob. média", "% faixa Baixo", "% faixa Médio", "% faixa Alto", "Sinais presentes (média)",
           "% com sinal ignorado", "% 60 anos ou mais", "% menos de 18 anos"]
    linhas = []
    for k, m in grupos.items():
        g = d[m]
        linhas.append([k, len(g), f"{g.p.median():.3f}".replace(".", ","), f"{g.p.mean():.3f}".replace(".", ","),
                       pct((g.faixa == "Baixo").mean(), 0), pct((g.faixa == "Médio").mean(), 0), pct((g.faixa == "Alto").mean(), 0),
                       f"{g.n_sim.mean():.2f}".replace(".", ","), pct(g.com_ign.mean(), 0),
                       pct((g.idade_n >= 5).mean(), 0), pct((g.idade_n <= 2).mean(), 0)])
    out(md(cab, linhas))

    out("\n#### Prevalência de cada sinal (valor 1) por grupo\n")
    linhas = []
    for k, m in grupos.items():
        g = d[m]
        linhas.append([k] + [pct((g[s_] == "1").mean(), 0) for s_ in SINAIS])
    out(md(["Grupo"] + [SINAIS[s_] for s_ in SINAIS], linhas))

    out("\n#### Faixa etária dos FN e dos FP (contagens)\n")
    linhas = [[nome, int(((d.idade_n == i) & grupos['FN']).sum()), int(((d.idade_n == i) & grupos['FP']).sum()),
               int(((d.idade_n == i) & d.y).sum()), int((d.idade_n == i).sum())] for i, nome in enumerate(IDADES)]
    out(md(["Faixa etária", "FN", "FP", "Positivos", "n"], linhas))

    out("\n#### Os FN são sistematicamente de baixo risco previsto?\n")
    fnp = d[grupos["FN"]].p
    vpp = d[grupos["VP"]].p
    out(f"- FN com probabilidade abaixo de {lim:.4f} (por definição, todos): {len(fnp)}; "
        f"entre eles, probabilidade mediana {fnp.median():.3f}, mínimo {fnp.min():.3f}, máximo {fnp.max():.3f}.".replace(".", ","))
    ate = (d.p < lim).sum()
    out(f"- Entre os {int(ate)} não alertados, a taxa observada de UTI foi {pct(fn / ate, 2)}; entre os alertados, {pct(tp / c.sum(), 2)}.")
    out(f"- Percentual dos não alertados com probabilidade entre 0,8 e 1,0 do limiar: "
        f"{pct(((d.p >= .8 * lim) & (d.p < lim)).sum() / ate, 0)}; FN nessa faixa: {int(((fnp >= .8 * lim)).sum())} de {len(fnp)}.")
    from scipy.stats import mannwhitneyu
    u = mannwhitneyu(fnp, d[~d.y & ~d.c].p, alternative="greater")
    out(f"- Teste de Mann-Whitney (FN contra VN, unilateral), p-valor {u.pvalue:.3g}: indica se os FN têm probabilidade prevista maior que a dos VN (se sim, o escore ordena parcialmente, embora todos estejam abaixo do corte).".replace(".", ",", 0))
    out(f"- Resolução do escore: como o escore usa só idade em 7 faixas e 6 sinais, há {d.p.nunique()} valores distintos de probabilidade no teste.")

    out("\n#### Sensibilidade e custo em cenários de limiar (apenas para discussão, sem alterar o limiar entregue)\n")
    linhas = []
    for nome, lm in [("Limiar entregue", lim), ("Metade do limiar", lim / 2), ("Mediana dos escores", float(d.p.median()))]:
        cc = (d.p >= lm).to_numpy()
        yy = d.y.to_numpy()
        t_ = int((yy & cc).sum())
        linhas.append([nome, f"{lm:.4f}".replace(".", ","), int(cc.sum()), pct(cc.mean(), 0), t_, int((yy & ~cc).sum()), int((~yy & cc).sum()),
                       pct(t_ / yy.sum(), 0), pct(t_ / cc.sum() if cc.sum() else np.nan)])
    out(md(["Cenário", "Limiar", "Alertas", "% alertados", "VP", "FN", "FP", "Sensibilidade", "Precisão"], linhas))

    out(f"\nBootstrap: {B} reamostragens com semente {SEMENTE_BOOT}, intervalo percentil de 95%, por recorte. Recortes com n<{MIN_N} são instáveis.")
    texto = "\n".join(partes) + "\n"
    if saida:
        Path(saida).write_text(texto, encoding="utf-8")
    else:
        print(texto)


if __name__ == "__main__":
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("csv", type=Path)
    ap.add_argument("--saida", type=Path, help="arquivo Markdown de saída (padrão: tela)")
    a = ap.parse_args()
    main(a.csv, a.saida)
