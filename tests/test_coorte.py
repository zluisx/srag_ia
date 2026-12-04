"""Testes das regras de qualidade do funil da coorte (scripts/treinar.selecionar_coorte).

Cada teste monta um CSV pequeno com fichas fictícias, uma válida e outras que quebram
uma única regra, e confere que só a válida chega ao fim. Rodam sem rede e sem o CSV original.

Uso, na raiz do projeto:
    python -m unittest tests.test_coorte -v
"""
import sys
import tempfile
import unittest
from pathlib import Path

import pandas as pd

RAIZ = Path(__file__).resolve().parents[1]
if str(RAIZ) not in sys.path:
    sys.path.insert(0, str(RAIZ))

from scripts.atributos import COMORBIDADES, SINAIS  # noqa: E402
from scripts.treinar import selecionar_coorte  # noqa: E402


def ficha(numero, **campos):
    """Ficha fictícia que passa em todas as regras; `campos` quebra uma regra de cada vez."""
    base = {
        "NU_NOTIFIC": str(numero), "SG_UF_NOT": "PI", "HOSPITAL": "1", "UTI": "1",
        "DT_SIN_PRI": "2026-03-01", "DT_NOTIFIC": "2026-03-03", "DT_INTERNA": "2026-03-04",
        "DT_ENTUTI": "2026-03-05", "NU_IDADE_N": "45", "TP_IDADE": "3",
        **{s: "2" for s in SINAIS}, **{c: "2" for c in COMORBIDADES},
    }
    base.update(campos)
    return base


class FunilDaCoorte(unittest.TestCase):
    def selecionar(self, *fichas):
        with tempfile.TemporaryDirectory() as pasta:
            caminho = Path(pasta) / "base.csv"
            pd.DataFrame(list(fichas)).to_csv(caminho, sep=";", index=False)
            dados, fluxo, _, _ = selecionar_coorte(caminho, 2026)
        return sorted(dados.NU_NOTIFIC), fluxo

    def test_ficha_valida_passa_por_todas_as_regras(self):
        numeros, fluxo = self.selecionar(ficha(1))
        self.assertEqual(numeros, ["1"])
        self.assertTrue(all(total == 1 for total in fluxo.values()))

    def test_cada_regra_descarta_a_ficha_que_a_quebra(self):
        casos = {
            "fora do Nordeste": {"SG_UF_NOT": "SP"},
            "não hospitalizado": {"HOSPITAL": "2"},
            "alvo ignorado": {"UTI": "9"},
            "admissão em outro ano": {"DT_SIN_PRI": "2025-03-01", "DT_NOTIFIC": "2025-03-03",
                                      "DT_INTERNA": "2025-03-04", "DT_ENTUTI": "2025-03-05"},
            "notificação depois da admissão": {"DT_NOTIFIC": "2026-03-10"},
            "sintomas depois da notificação": {"DT_SIN_PRI": "2026-03-04"},
            "UTI 2 com data de entrada": {"UTI": "2"},
            "entrada na UTI antes da admissão": {"DT_ENTUTI": "2026-03-01"},
            "idade acima do limite em anos": {"NU_IDADE_N": "151"},
            "idade acima do limite em dias": {"NU_IDADE_N": "31", "TP_IDADE": "1"},
            "idade acima do limite em meses": {"NU_IDADE_N": "12", "TP_IDADE": "2"},
            "unidade de idade desconhecida": {"TP_IDADE": "4"},
            "nenhum sinal conhecido": {s: "9" for s in SINAIS},
            "código de sinal inválido": {"FEBRE": "3"},
            "código de comorbidade inválido": {"ASMA": "5"},
        }
        for numero, (nome, campos) in enumerate(casos.items(), start=2):
            with self.subTest(regra=nome):
                numeros, _ = self.selecionar(ficha(1), ficha(numero, **campos))
                self.assertEqual(numeros, ["1"])

    def test_identificador_duplicado_descarta_as_duas_fichas(self):
        numeros, fluxo = self.selecionar(ficha(1), ficha(7), ficha(7))
        self.assertEqual(numeros, ["1"])
        self.assertEqual(fluxo["Identificador único e presente"], 1)

    def test_uti_1_sem_data_de_entrada_e_aceita(self):
        numeros, _ = self.selecionar(ficha(1, DT_ENTUTI=""))
        self.assertEqual(numeros, ["1"])

    def test_limites_exatos_da_idade_sao_aceitos(self):
        numeros, _ = self.selecionar(ficha(1, NU_IDADE_N="150"),
                                     ficha(2, NU_IDADE_N="30", TP_IDADE="1"),
                                     ficha(3, NU_IDADE_N="11", TP_IDADE="2"))
        self.assertEqual(numeros, ["1", "2", "3"])


if __name__ == "__main__":
    unittest.main()
