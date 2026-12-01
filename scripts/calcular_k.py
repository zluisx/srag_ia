"""Medida defensiva de k-anonimato sobre os atributos do modelo (GOV-3).

Uso (na raiz do projeto):
    python -m scripts.calcular_k data/INFLUD25-23-11-2026.csv [--saida docs/k-anonimato.json]

O que faz:
  * le o CSV em blocos, apenas as colunas necessarias;
  * reproduz a coorte de treino chamando scripts.treinar.selecionar_coorte (mesmas regras, nada e gravado);
  * categoriza os atributos com scripts.atributos.categorizar (faixa etaria + seis sinais + doze doencas previas);
  * conta o tamanho de cada classe de equivalencia (registros com a mesma combinacao).

Quase-identificadores medidos (todos em agregado):
  A. faixa etaria x seis sinais x doze doencas previas (o que entra no modelo);
  B. faixa etaria sozinha;
  C. faixa etaria x UF de notificacao;
  D. faixa etaria x municipio de notificacao (ID_MUNICIP/CO_MUN_NOT, se existir);
  E. faixa etaria x UF x todas as entradas, apenas como pior caso informativo.

Uso defensivo: a UF e o municipio so servem a esta medicao de risco. O script NAO imprime nem grava
linhas de pacientes, apenas contagens por faixa de k. Nenhuma tentativa de reidentificacao e feita.
k mede so a coorte selecionada; nao mede risco de cruzamento com bases externas.
"""
import argparse
import json
import sys
from datetime import datetime, timezone
from pathlib import Path

import numpy as np
import pandas as pd

RAIZ = Path(__file__).resolve().parents[1]
if str(RAIZ) not in sys.path:
    sys.path.insert(0, str(RAIZ))

from scripts.atributos import CATEGORICAS, COMORBIDADES, ENTRADAS, SINAIS, categorizar  # noqa: E402
from scripts.treinar import selecionar_coorte  # noqa: E402

FAIXAS_K = [(1, 1), (2, 4), (5, 9), (10, 29), (30, 99), (100, 999), (1000, None)]


def coorte(caminho, ano):
    colunas = pd.read_csv(caminho, sep=";", nrows=0).columns
    mun = [c for c in ("CO_MUN_NOT", "ID_MUNICIP") if c in colunas][:1]
    dados, fluxo, _, _ = selecionar_coorte(caminho, ano, mun)
    municipios = dados[mun[0]].fillna("?") if mun else None
    return categorizar(dados[ENTRADAS]), dados.SG_UF_NOT, municipios, mun, fluxo


def resumir(chaves, nome):
    """Agrega o tamanho das classes de equivalencia; nada individual e devolvido."""
    tamanhos = chaves.value_counts()
    k = tamanhos.to_numpy()
    n = int(k.sum())
    registros_k = {}
    classes_k = {}
    for lim in (2, 5, 10, 30):
        sel = k < lim
        classes_k[f"k<{lim}"] = int(sel.sum())
        registros_k[f"k<{lim}"] = int(k[sel].sum())
    faixas = []
    for lo, hi in FAIXAS_K:
        sel = (k >= lo) & (k <= hi) if hi else (k >= lo)
        rotulo = f"{lo}" if hi == lo else (f"{lo} a {hi}" if hi else f"{lo} ou mais")
        faixas.append({"faixa_k": rotulo, "classes": int(sel.sum()), "registros": int(k[sel].sum()),
                       "pct_registros": round(100 * k[sel].sum() / n, 3)})
    return {"quase_identificador": nome, "registros": n, "classes": int(len(k)),
            "k_minimo": int(k.min()), "k_mediana_por_classe": float(np.median(k)),
            "k_mediana_por_registro": float(np.median(np.repeat(k, k))),
            "classes_abaixo": classes_k, "registros_abaixo": registros_k,
            "pct_registros_k_menor_5": round(100 * registros_k["k<5"] / n, 3),
            "pct_registros_k_menor_10": round(100 * registros_k["k<10"] / n, 3),
            "distribuicao": faixas}


def chave(*colunas):
    """Concatena colunas categorizadas em uma unica chave de classe de equivalencia."""
    base = colunas[0].astype(str)
    for c in colunas[1:]:
        base = base + "|" + c.astype(str)
    return base


def executar(caminho):
    meta = json.loads((RAIZ / "backend/src/main/resources/modelo/metadados.json").read_text(encoding="utf-8"))
    atributos, ufs, municipios, col_mun, fluxo = coorte(caminho, meta["ano_admissao"])
    if fluxo != meta["coorte"]:
        raise ValueError("A coorte diverge dos metadados do modelo.")
    idade = atributos["idade"]
    sinais = [atributos[c] for c in SINAIS]
    entradas = [atributos[c] for c in CATEGORICAS]  # seis sinais e doze doenças prévias
    medidas = [
        resumir(chave(idade, *entradas), "A. faixa etária x seis sinais x doze doenças prévias (entradas do modelo)"),
        resumir(chave(idade, *sinais), "A2. faixa etária x seis sinais"),
        resumir(idade, "B. faixa etária sozinha"),
        resumir(chave(idade, ufs), "C. faixa etária x UF de notificação"),
    ]
    if municipios is not None:
        medidas.append(resumir(chave(idade, municipios), f"D. faixa etária x município ({col_mun[0]})"))
    medidas.append(resumir(chave(idade, ufs, *entradas), "E. faixa etária x UF x todas as entradas (pior caso)"))
    return {"versao": meta["versao"], "gerado_em": datetime.now(timezone.utc).strftime("%Y-%m-%d"), "coorte": fluxo,
            "coluna_municipio": col_mun[0] if col_mun else None, "medidas": medidas}


def main():
    ap = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    ap.add_argument("csv")
    ap.add_argument("--saida", default=None, help="JSON agregado opcional")
    args = ap.parse_args()
    r = executar(args.csv)
    print("Coorte:", json.dumps(r["coorte"], ensure_ascii=False))
    for m in r["medidas"]:
        print(f"\n{m['quase_identificador']}")
        print(f"  registros={m['registros']} classes={m['classes']} k_min={m['k_minimo']} "
              f"mediana(classe)={m['k_mediana_por_classe']} mediana(registro)={m['k_mediana_por_registro']}")
        print(f"  classes k<5={m['classes_abaixo']['k<5']} registros k<5={m['registros_abaixo']['k<5']} "
              f"({m['pct_registros_k_menor_5']}%) | classes k<10={m['classes_abaixo']['k<10']} "
              f"registros k<10={m['registros_abaixo']['k<10']} ({m['pct_registros_k_menor_10']}%)")
        for f in m["distribuicao"]:
            print(f"    k {f['faixa_k']}: classes={f['classes']} registros={f['registros']} ({f['pct_registros']}%)")
    if args.saida:
        Path(args.saida).write_text(json.dumps(r, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()
