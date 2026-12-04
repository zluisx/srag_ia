"""A documentação não pode divergir dos metadados do modelo nem do código.

Rode junto dos demais: python -m unittest discover -s tests -t .
"""
import json
import re
import unittest
from pathlib import Path

RAIZ = Path(__file__).resolve().parents[1]
META = json.loads((RAIZ / "backend/src/main/resources/modelo/metadados.json").read_text(encoding="utf-8"))
DOCS = [RAIZ / "README.md", *sorted((RAIZ / "docs").glob("*.md"))]
JSONS = sorted((RAIZ / "docs").glob("*.json"))


def milhar(n):
    return f"{n:,}".replace(",", ".")


def virgula(x, casas=4):
    return f"{x:.{casas}f}".replace(".", ",")


def ler(caminho):
    return Path(caminho).read_text(encoding="utf-8")


class VersaoTest(unittest.TestCase):
    def test_todo_identificador_de_versao_e_o_vigente(self):
        for arquivo in [*DOCS, *JSONS, *(RAIZ / "backend/src/main/resources/static").glob("*.js")]:
            for achado in re.findall(r"uti-[0-9a-f]{12}", ler(arquivo)):
                with self.subTest(arquivo=arquivo.name, versao=achado):
                    self.assertEqual(achado, META["versao"])

    def test_referencia_de_equivalencia_e_da_versao_vigente(self):
        fixture = json.loads(ler(RAIZ / "backend/src/test/resources/equivalencia.json"))
        self.assertEqual(fixture["versao"], META["versao"])


class NumerosTest(unittest.TestCase):
    def test_model_card_traz_os_numeros_dos_metadados(self):
        card = ler(RAIZ / "docs/model-card.md")
        t = META["teste"]
        esperados = {
            "coorte final": milhar(list(META["coorte"].values())[-1]),
            "treino": milhar(META["n_treino"]),
            "teste": milhar(META["n_teste"]),
            "positivos no treino": milhar(META["positivos_treino"]),
            "positivos no teste": milhar(META["positivos_teste"]),
            "AUROC": virgula(t["roc_auc"]),
            "verdadeiros positivos": milhar(t["vp"]),
            "falsos positivos": milhar(t["fp"]),
        }
        for nome, texto in esperados.items():
            with self.subTest(numero=nome):
                self.assertIn(texto, card)

    def test_readme_cita_a_base_e_a_coorte_do_modelo(self):
        readme = ler(RAIZ / "README.md")
        self.assertIn(META["arquivo"], readme)
        self.assertIn(milhar(list(META["coorte"].values())[-1]), readme)
        self.assertIn(milhar(list(META["coorte"].values())[0]), readme)

    def test_inventario_cobre_as_194_colunas(self):
        linhas = [l for l in ler(RAIZ / "docs/destino-colunas.tsv").splitlines() if l.strip()]
        self.assertEqual(len(linhas) - 1, 194)
        for doc in ("README.md", "docs/model-card.md"):
            self.assertIn("194", ler(RAIZ / doc), doc)

    def test_validade_do_jwt_e_a_dos_documentos(self):
        codigo = ler(RAIZ / "backend/src/main/java/br/edu/srag/service/TokenService.java")
        self.assertIn("validade-segundos:1800", codigo)
        for doc in ("README.md", "docs/governanca.md"):
            self.assertIn("30 minutos", ler(RAIZ / doc), doc)

    def test_retencao_e_a_mesma_no_readme_na_governanca_e_na_tela(self):
        for caminho in ("README.md", "docs/governanca.md", "backend/src/main/resources/static/app.js"):
            self.assertIn("30 dias", ler(RAIZ / caminho), caminho)

    def test_documentos_nao_citam_artefatos_que_nao_existem_mais(self):
        for arquivo in DOCS:
            texto = ler(arquivo)
            for morto in ("escores.json", "INFLUD25-23-11-2026"):
                with self.subTest(arquivo=arquivo.name, termo=morto):
                    self.assertNotIn(morto, texto)


if __name__ == "__main__":
    unittest.main()
