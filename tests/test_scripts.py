"""Testes dos scripts de dados e treino. Rodam sem rede e sem o CSV original.

Uso, na raiz do projeto:
    python -m unittest discover -s tests -t . -v
"""
import hashlib
import shutil
import sys
import tempfile
import unittest
from pathlib import Path
from unittest import mock

import pandas as pd

RAIZ = Path(__file__).resolve().parents[1]
if str(RAIZ) not in sys.path:
    sys.path.insert(0, str(RAIZ))

from scripts import baixar_base, calcular_k  # noqa: E402
from scripts.atributos import COMORBIDADES, IDADES, SINAIS, categorizar  # noqa: E402


def linha(idade="30", unidade="3", **campos):
    base = {campo: "2" for campo in [*SINAIS, *COMORBIDADES]}
    base.update(campos)
    return {"NU_IDADE_N": idade, "TP_IDADE": unidade, **base}


def categorias(*linhas):
    return categorizar(pd.DataFrame(list(linhas)))


class CategorizarTest(unittest.TestCase):
    def test_limites_das_faixas_etarias(self):
        esperado = {"0": 0, "1": 1, "4": 1, "5": 2, "17": 2, "18": 3, "39": 3, "40": 4,
                    "59": 4, "60": 5, "79": 5, "80": 6, "110": 6}
        for anos, faixa in esperado.items():
            with self.subTest(anos=anos):
                self.assertEqual(categorias(linha(anos))["idade"].iloc[0], str(faixa))

    def test_cada_faixa_tem_rotulo(self):
        self.assertEqual(len(IDADES), 7)

    def test_bebes_em_dias_ou_meses_ficam_em_menos_de_1_ano(self):
        self.assertEqual(categorias(linha("20", "1"))["idade"].iloc[0], "0")
        self.assertEqual(categorias(linha("11", "2"))["idade"].iloc[0], "0")

    def test_sinal_ausente_vira_nao_informado(self):
        saida = categorias(linha(FEBRE=None), linha(FEBRE=""))
        self.assertEqual(list(saida["FEBRE"]), ["9", "9"])

    def test_rejeita_idade_ou_unidade_incompativel(self):
        for caso in (linha("31", "1"), linha("12", "2"), linha("151", "3"), linha("-1", "3"),
                     linha("2.5", "3"), linha("30", "4")):
            with self.subTest(caso=caso), self.assertRaises(ValueError):
                categorias(caso)

    def test_rejeita_codigo_de_sinal_invalido(self):
        with self.assertRaises(ValueError):
            categorias(linha(TOSSE="3"))

    def test_comorbidade_so_conta_quando_sim(self):
        saida = categorias(linha(ASMA="1"), linha(ASMA="2"), linha(ASMA="9"), linha(ASMA=None), linha(ASMA=""))
        self.assertEqual(list(saida["ASMA"]), ["1", "2", "2", "2", "2"])

    def test_rejeita_codigo_de_comorbidade_invalido(self):
        with self.assertRaises(ValueError):
            categorias(linha(DIABETES="3"))

    def test_saida_tem_idade_sinais_e_comorbidades(self):
        self.assertEqual(list(categorias(linha()).columns), ["idade", *SINAIS, *COMORBIDADES])

    def test_nao_altera_o_indice_nem_as_linhas(self):
        dados = pd.DataFrame([linha("5"), linha("70")], index=[10, 20])
        self.assertEqual(list(categorizar(dados).index), [10, 20])


class KAnonimatoTest(unittest.TestCase):
    def test_chave_concatena_colunas(self):
        resultado = calcular_k.chave(pd.Series(["a", "b"]), pd.Series([1, 2]))
        self.assertEqual(list(resultado), ["a|1", "b|2"])

    def test_resumo_conta_classes_e_registros_abaixo_do_limite(self):
        chaves = pd.Series(["x"] * 12 + ["y"] * 3 + ["z"])
        r = calcular_k.resumir(chaves, "teste")
        self.assertEqual((r["registros"], r["classes"], r["k_minimo"]), (16, 3, 1))
        self.assertEqual(r["classes_abaixo"]["k<2"], 1)
        self.assertEqual(r["registros_abaixo"]["k<5"], 4)
        self.assertEqual(r["registros_abaixo"]["k<10"], 4)
        self.assertEqual(r["pct_registros_k_menor_5"], 25.0)
        self.assertEqual(sum(f["registros"] for f in r["distribuicao"]), 16)

    def test_resumo_so_devolve_agregados(self):
        r = calcular_k.resumir(pd.Series(["a", "a", "b"]), "teste")
        self.assertEqual(set(r), {"quase_identificador", "registros", "classes", "k_minimo",
                                  "k_mediana_por_classe", "k_mediana_por_registro", "classes_abaixo",
                                  "registros_abaixo", "pct_registros_k_menor_5",
                                  "pct_registros_k_menor_10", "distribuicao"})


class BaixarBaseTest(unittest.TestCase):
    def setUp(self):
        self.pasta = Path(tempfile.mkdtemp())
        self.addCleanup(shutil.rmtree, self.pasta, ignore_errors=True)

    def arquivo(self, conteudo=b"conteudo"):
        caminho = self.pasta / "dados.csv"
        caminho.write_bytes(conteudo)
        return caminho

    def test_verificar_aceita_o_hash_esperado(self):
        caminho = self.arquivo()
        with mock.patch.object(baixar_base, "SHA256", hashlib.sha256(b"conteudo").hexdigest()):
            baixar_base.verificar(caminho)

    def test_verificar_recusa_conteudo_diferente(self):
        caminho = self.arquivo(b"adulterado")
        with mock.patch.object(baixar_base, "SHA256", hashlib.sha256(b"conteudo").hexdigest()):
            with self.assertRaises(ValueError):
                baixar_base.verificar(caminho)

    def test_baixar_reaproveita_arquivo_valido_sem_usar_a_rede(self):
        destino = self.pasta / baixar_base.URL.rsplit("/", 1)[1]
        destino.write_bytes(b"conteudo")
        with mock.patch.object(baixar_base, "SHA256", hashlib.sha256(b"conteudo").hexdigest()), \
                mock.patch.object(baixar_base, "urlopen", side_effect=AssertionError("não deveria baixar")):
            self.assertEqual(baixar_base.baixar(self.pasta), destino)

    def test_baixar_nao_deixa_arquivo_quando_a_verificacao_falha(self):
        resposta = mock.MagicMock()
        resposta.__enter__.return_value = __import__("io").BytesIO(b"corrompido")
        with mock.patch.object(baixar_base, "SHA256", hashlib.sha256(b"conteudo").hexdigest()), \
                mock.patch.object(baixar_base, "urlopen", return_value=resposta):
            with self.assertRaises(ValueError):
                baixar_base.baixar(self.pasta)
        self.assertEqual(list(self.pasta.glob("*")), [], "nenhum arquivo parcial ou inválido pode sobrar")

    def test_url_e_https(self):
        self.assertTrue(baixar_base.URL.startswith("https://"))


if __name__ == "__main__":
    unittest.main()
