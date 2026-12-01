"""Intervalos de confiança de 95% das métricas do teste final.

Uso (na raiz do projeto): python -m scripts.incerteza_teste data/INFLUD26-23-11-2026.csv

Reproduz a divisão 80/20 do treino (mesma coorte e semente), aplica o modelo/pipeline.joblib e calcula:
- sensibilidade e precisão com intervalo de Wilson;
- AUROC e AP com intervalo por bootstrap (1.000 reamostragens, semente 42).
Grava docs/incerteza-teste.json e atualiza o trecho entre as marcas no docs/model-card.md. Não altera o modelo.
"""
import argparse
import json
import re
from pathlib import Path

import joblib
import numpy as np
from sklearn.metrics import average_precision_score, roc_auc_score
from sklearn.model_selection import train_test_split

from scripts import treinar as T

RAIZ = Path(__file__).resolve().parents[1]
METADADOS = RAIZ / "backend/src/main/resources/modelo/metadados.json"
INICIO, FIM = "<!-- incerteza:inicio -->", "<!-- incerteza:fim -->"
REAMOSTRAGENS = 1000


def wilson(sucessos, n, z=1.96):
    p = sucessos / n
    d = 1 + z * z / n
    centro = p + z * z / (2 * n)
    margem = z * np.sqrt(p * (1 - p) / n + z * z / (4 * n * n))
    return float((centro - margem) / d), float((centro + margem) / d)


def pc(x):
    return f"{100 * x:.1f}".replace(".", ",")


def main():
    ap = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    ap.add_argument("csv", type=Path)
    args = ap.parse_args()
    meta = json.loads(METADADOS.read_text(encoding="utf-8"))
    dados, _, _, _ = T.selecionar_coorte(args.csv, meta["ano_admissao"])
    x, y = dados[T.ENTRADAS], dados.UTI.eq("1").astype(int)
    _, xv, _, yv = train_test_split(x, y, test_size=.2, random_state=T.SEMENTE, stratify=y)
    p = joblib.load(RAIZ / "modelo/pipeline.joblib").predict_proba(xv)[:, 1]
    yv = yv.to_numpy()
    alerta = p >= meta["limiar"]
    vp, fp = int((alerta & (yv == 1)).sum()), int((alerta & (yv == 0)).sum())
    sens, prec = wilson(vp, int(yv.sum())), wilson(vp, vp + fp)
    sorteio = np.random.default_rng(T.SEMENTE)
    aucs, aps = [], []
    for _ in range(REAMOSTRAGENS):
        i = sorteio.integers(0, len(yv), len(yv))
        if yv[i].min() == yv[i].max():
            continue
        aucs.append(roc_auc_score(yv[i], p[i]))
        aps.append(average_precision_score(yv[i], p[i]))
    saida = {"versao_modelo": meta["versao"], "n_teste": int(len(yv)), "positivos": int(yv.sum()),
             "sensibilidade": {"valor": vp / int(yv.sum()), "ic95_wilson": sens},
             "precisao": {"valor": vp / (vp + fp), "ic95_wilson": prec},
             "auroc": {"valor": float(roc_auc_score(yv, p)), "ic95_bootstrap": [float(np.percentile(aucs, 2.5)), float(np.percentile(aucs, 97.5))]},
             "ap": {"valor": float(average_precision_score(yv, p)), "ic95_bootstrap": [float(np.percentile(aps, 2.5)), float(np.percentile(aps, 97.5))]},
             "reamostragens": REAMOSTRAGENS}
    (RAIZ / "docs/incerteza-teste.json").write_text(json.dumps(saida, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    f4 = lambda v: f"{v:.4f}".replace(".", ",")
    frase = (f"{INICIO}\n**Incerteza.** Com {saida['positivos']} pacientes com UTI no teste, os intervalos de 95% são: sensibilidade {pc(saida['sensibilidade']['valor'])}% "
             f"({pc(sens[0])}% a {pc(sens[1])}%), precisão {pc(saida['precisao']['valor'])}% ({pc(prec[0])}% a {pc(prec[1])}%), AUROC {f4(saida['auroc']['valor'])} "
             f"({f4(saida['auroc']['ic95_bootstrap'][0])} a {f4(saida['auroc']['ic95_bootstrap'][1])}) e AP {f4(saida['ap']['valor'])} "
             f"({f4(saida['ap']['ic95_bootstrap'][0])} a {f4(saida['ap']['ic95_bootstrap'][1])}). Wilson para proporções e bootstrap de {REAMOSTRAGENS} reamostragens "
             f"para AUROC e AP ([incerteza-teste.json](incerteza-teste.json)).\n{FIM}")
    card = RAIZ / "docs/model-card.md"
    texto = card.read_text(encoding="utf-8")
    if INICIO in texto:
        texto = re.sub(re.escape(INICIO) + r".*?" + re.escape(FIM), lambda _: frase, texto, flags=re.S)
    else:
        marca = "A calibração por quintis"
        assert marca in texto, "trecho de referência do model card não encontrado"
        texto = texto.replace(marca, frase + "\n\n" + marca, 1)
    card.write_text(texto, encoding="utf-8")
    print(json.dumps(saida, indent=1))


if __name__ == "__main__":
    main()
