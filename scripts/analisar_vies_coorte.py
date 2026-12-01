"""Mede o viés de seleção da coorte e o efeito do ano parcial.

Uso (na raiz do projeto): python -m scripts.analisar_vies_coorte data/INFLUD26-23-11-2026.csv

1. Compara quem o filtro "sintomas e notificação até a admissão" mantém e quem exclui (taxa de UTI e faixa etária).
2. Mostra a taxa de UTI por mês de admissão na coorte, porque o extrato é parcial (23/11) e desfechos recentes
   podem estar sub-registrados.
Grava docs/vies-coorte.json. Não altera artefatos do modelo. As regras repetem as primeiras etapas de
scripts.treinar.selecionar_coorte (identificador único, hospitalização, alvo conhecido, ano de admissão).
"""
import argparse
import json
from pathlib import Path

import numpy as np
import pandas as pd

from scripts import treinar as T
from scripts.atributos import IDADES
from scripts.perfil_base import NORDESTE

RAIZ = Path(__file__).resolve().parents[1]
METADADOS = RAIZ / "backend/src/main/resources/modelo/metadados.json"
COLUNAS = ["NU_NOTIFIC", "SG_UF_NOT", "HOSPITAL", "UTI", "DT_INTERNA", "DT_NOTIFIC", "DT_SIN_PRI", "NU_IDADE_N", "TP_IDADE"]


def faixa(d):
    idade = pd.to_numeric(d.NU_IDADE_N, errors="coerce")
    anos = idade.where(d.TP_IDADE.eq("3"), 0)
    return pd.cut(anos, [-1, 0.99, 4, 17, 39, 59, 79, 200], labels=IDADES).astype(str)


def resumo(d):
    return {"n": int(len(d)), "taxa_uti": round(float(d.uti.mean()), 4),
            "faixas": {k: round(float(v), 4) for k, v in d.faixa.value_counts(normalize=True).sort_index().items()}}


def main():
    ap = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    ap.add_argument("csv", type=Path)
    args = ap.parse_args()
    ano = json.loads(METADADOS.read_text(encoding="utf-8"))["ano_admissao"]
    blocos = pd.read_csv(args.csv, sep=";", dtype=str, usecols=COLUNAS, chunksize=30000)
    d = pd.concat([b[b.SG_UF_NOT.isin(NORDESTE)] for b in blocos], ignore_index=True)
    d = d[d.NU_NOTIFIC.notna() & ~d.NU_NOTIFIC.duplicated(keep=False)]
    d = d[d.HOSPITAL.eq("1") & d.UTI.isin(["1", "2"])].copy()
    for c in ("DT_INTERNA", "DT_SIN_PRI", "DT_NOTIFIC"):
        d[c] = pd.to_datetime(d[c], errors="coerce", utc=True, format="ISO8601")
    d = d[d.DT_INTERNA.dt.year.eq(ano)].copy()
    d["mantido"] = (d.DT_SIN_PRI <= d.DT_NOTIFIC) & (d.DT_NOTIFIC <= d.DT_INTERNA)
    d["uti"] = d.UTI.eq("1")
    d["faixa"] = faixa(d)
    ex = d[~d.mantido]
    saida = {"ano_admissao": ano, "registros_antes_do_filtro": int(len(d)),
             "mantidos": resumo(d[d.mantido]), "excluidos": resumo(ex),
             "excluidos_por_notificacao_depois_da_internacao": int((ex.DT_NOTIFIC > ex.DT_INTERNA).sum()),
             "excluidos_por_sintomas_depois_da_notificacao": int((ex.DT_SIN_PRI > ex.DT_NOTIFIC).sum()),
             "excluidos_por_data_ausente": int(ex[["DT_SIN_PRI", "DT_NOTIFIC", "DT_INTERNA"]].isna().any(axis=1).sum())}
    # Efeito do ano parcial: taxa de UTI por mês de admissão, só na coorte do modelo.
    coorte, _, _, _ = T.selecionar_coorte(args.csv, ano)
    mes = coorte.DT_INTERNA.dt.month
    saida["por_mes_na_coorte"] = {int(m): {"n": int((mes == m).sum()), "taxa_uti": round(float(coorte.UTI[mes == m].eq("1").mean()), 4)}
                                  for m in sorted(mes.unique())}
    (RAIZ / "docs/vies-coorte.json").write_text(json.dumps(saida, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(json.dumps(saida, indent=1, ensure_ascii=False))


if __name__ == "__main__":
    main()
