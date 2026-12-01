"""Gera a referência de equivalência Python x Java: probabilidades do pipeline.joblib para fichas de exemplo.

Uso (na raiz do projeto):
    python -m scripts.gerar_equivalencia

Grava backend/src/test/resources/equivalencia.json com os extremos e 500 fichas sorteadas (semente fixa).
O teste EquivalenciaPythonTest confere cada probabilidade contra a inferência do Java e falha se o arquivo
foi gerado para outra versão do modelo. Regere depois de retreinar.
"""
import itertools
import json
import random
from pathlib import Path

import joblib
import pandas as pd

from scripts.atributos import CATEGORICAS, COMORBIDADES, ENTRADAS, IDADES, REPRESENTANTES, SINAIS

RAIZ = Path(__file__).resolve().parents[1]
DESTINO = RAIZ / "backend/src/test/resources/equivalencia.json"
METADADOS = RAIZ / "backend/src/main/resources/modelo/metadados.json"
SORTEADAS = 500
SEMENTE = 42


def fichas():
    """Extremos (todas as combinações de idade x sinais uniformes x comorbidades uniformes) e fichas sorteadas."""
    lista = []
    for idade, sinais, comorb in itertools.product(range(len(IDADES)), "12", "129"):
        lista.append({"idade": idade, "sinais": dict.fromkeys(SINAIS, sinais), "comorbidades": dict.fromkeys(COMORBIDADES, comorb)})
    # sinais todos ignorados é inválido na API; aqui o extremo é "um sinal conhecido e cinco ignorados"
    for idade in range(len(IDADES)):
        s = dict.fromkeys(SINAIS, "9")
        s["SATURACAO"] = "1"
        lista.append({"idade": idade, "sinais": s, "comorbidades": dict.fromkeys(COMORBIDADES, "9")})
    sorteio = random.Random(SEMENTE)
    while len(lista) < SORTEADAS + 42 + 7:
        sinais = {c: sorteio.choice("129") for c in SINAIS}
        if all(v == "9" for v in sinais.values()):
            continue  # a API exige ao menos um sinal conhecido
        lista.append({"idade": sorteio.randrange(len(IDADES)), "sinais": sinais,
                      "comorbidades": {c: sorteio.choice("129") for c in COMORBIDADES}})
    return lista


def main():
    modelo = joblib.load(RAIZ / "modelo/pipeline.joblib")
    meta = json.loads(METADADOS.read_text(encoding="utf-8"))
    lista = fichas()
    # O pipeline recebe o formato original da base: idade em anos (representante da faixa) e unidade 3.
    linhas = [{"NU_IDADE_N": str(REPRESENTANTES[f["idade"]]), "TP_IDADE": "3", **f["sinais"], **f["comorbidades"]} for f in lista]
    prob = modelo.predict_proba(pd.DataFrame(linhas, columns=ENTRADAS))[:, 1]
    for f, p in zip(lista, prob):
        f["probabilidade"] = float(p)
    DESTINO.parent.mkdir(parents=True, exist_ok=True)
    DESTINO.write_text(json.dumps({"versao": meta["versao"], "fichas": lista}, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    print(f"{len(lista)} fichas gravadas em {DESTINO} (versão {meta['versao']}; {len(CATEGORICAS)} atributos categóricos)")


if __name__ == "__main__":
    main()
