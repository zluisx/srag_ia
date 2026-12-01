"""Mede quanto as doze doenças prévias melhoram o modelo (princípio da necessidade, LGPD art. 6, III).

Uso (na raiz do projeto): python -m scripts.ganho_comorbidades data/INFLUD26-23-11-2026.csv

Treina a regressão logística (mesmo C do modelo oficial) com e sem as comorbidades, na mesma coorte e na mesma
divisão 80/20, e grava docs/ganho-comorbidades.json. Não altera nenhum artefato do modelo.
"""
import argparse
import json
from pathlib import Path

import numpy as np
from sklearn.compose import ColumnTransformer
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import average_precision_score, roc_auc_score
from sklearn.model_selection import StratifiedKFold, cross_val_predict, train_test_split
from sklearn.pipeline import Pipeline
from sklearn.preprocessing import FunctionTransformer, OneHotEncoder

from scripts import treinar as T
from scripts.atributos import CATEGORICAS, SINAIS, categorizar

RAIZ = Path(__file__).resolve().parents[1]
METADADOS = RAIZ / "backend/src/main/resources/modelo/metadados.json"


def pipeline(colunas, c):
    prep = ColumnTransformer([("categorias", OneHotEncoder(handle_unknown="ignore"), ["idade", *colunas])])
    return Pipeline([("dominio", FunctionTransformer(categorizar)), ("preparo", prep),
                     ("classificador", LogisticRegression(max_iter=2000, C=c))])


def medir(colunas, c, xt, yt, xv, yv, cv):
    modelo = pipeline(colunas, c)
    p = cross_val_predict(modelo, xt, yt, cv=cv, method="predict_proba")[:, 1]
    dobras = list(cv.split(xt, yt))
    modelo.fit(xt, yt)
    teste = modelo.predict_proba(xv)[:, 1]
    return {"ap_cv": float(np.mean([average_precision_score(yt.iloc[i], p[i]) for _, i in dobras])),
            "auroc_cv": float(np.mean([roc_auc_score(yt.iloc[i], p[i]) for _, i in dobras])),
            "ap_teste": float(average_precision_score(yv, teste)), "auroc_teste": float(roc_auc_score(yv, teste))}


def main():
    ap = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    ap.add_argument("csv", type=Path)
    meta = json.loads(METADADOS.read_text(encoding="utf-8"))
    args = ap.parse_args()
    dados, _, _, _ = T.selecionar_coorte(args.csv, meta["ano_admissao"])
    x, y = dados[T.ENTRADAS], dados.UTI.eq("1").astype(int)
    xt, xv, yt, yv = train_test_split(x, y, test_size=.2, random_state=T.SEMENTE, stratify=y)
    cv = StratifiedKFold(n_splits=5, shuffle=True, random_state=T.SEMENTE)
    sem = medir(list(SINAIS), meta["melhor_C"], xt, yt, xv, yv, cv)
    com = medir(list(CATEGORICAS), meta["melhor_C"], xt, yt, xv, yv, cv)
    saida = {"versao_modelo": meta["versao"], "C": meta["melhor_C"], "sem_comorbidades": sem, "com_comorbidades": com,
             "ganho": {k: com[k] - sem[k] for k in sem}}
    (RAIZ / "docs/ganho-comorbidades.json").write_text(json.dumps(saida, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(json.dumps(saida, indent=2))


if __name__ == "__main__":
    main()
