"""Cada campo usado pelo modelo precisa estar no catálogo, com as duas classificações."""
import json
import re
import unittest
from pathlib import Path

from scripts.colunas import CONTROLE

RAIZ = Path(__file__).resolve().parents[1]
META = json.loads((RAIZ / "backend/src/main/resources/modelo/metadados.json").read_text(encoding="utf-8"))
CAMPOS = [*CONTROLE, "NU_IDADE_N", "TP_IDADE", *META["ordem"], *META["ordem_comorbidades"]]
LGPD = ("Pessoal sensível", "Pessoal", "Não pessoal", "Não pessoal (isolada)")
CONFIDENCIALIDADE = ("Público", "Interno", "Confidencial", "Restrito")


def linhas_de_tabela(caminho):
    return [l for l in (RAIZ / caminho).read_text(encoding="utf-8").splitlines() if l.startswith("|")]


def linha_do_campo(linhas, campo):
    padrao = rf"(?<![A-Z_]){campo}(?![A-Z_])"
    return next((l for l in linhas if re.search(padrao, l.split("|")[1])), None)


class CatalogoTest(unittest.TestCase):
    def test_dicionario_tem_todos_os_campos_com_percentuais(self):
        linhas = linhas_de_tabela("docs/dicionario-de-dados.md")
        qualidade = json.loads((RAIZ / "docs/qualidade.json").read_text(encoding="utf-8"))
        for campo in CAMPOS:
            with self.subTest(campo=campo):
                linha = next((l for l in linhas if l.startswith(f"| {campo} |")), None)
                self.assertIsNotNone(linha, "campo ausente do dicionário")
                antes = f"{qualidade['percentual_em_branco_antes_nordeste'][campo]:.3f}".replace(".", ",")
                self.assertIn(antes, linha, "percentual em branco diferente do qualidade.json")

    def test_governanca_classifica_cada_campo_em_duas_dimensoes(self):
        linhas = linhas_de_tabela("docs/governanca.md")
        for campo in CAMPOS:
            with self.subTest(campo=campo):
                linha = linha_do_campo(linhas, campo)
                self.assertIsNotNone(linha, "campo ausente da classificação")
                colunas = [c.strip() for c in linha.split("|")[2:4]]
                self.assertIn(colunas[0], LGPD)
                self.assertIn(colunas[1], CONFIDENCIALIDADE)

    def test_dado_de_saude_e_sempre_sensivel_e_restrito(self):
        linhas = linhas_de_tabela("docs/governanca.md")
        for campo in [*META["ordem"], *META["ordem_comorbidades"], "UTI", "HOSPITAL"]:
            with self.subTest(campo=campo):
                linha = linha_do_campo(linhas, campo)
                self.assertIn("| Pessoal sensível | Restrito |", linha)


if __name__ == "__main__":
    unittest.main()
