"""O front-end só pode usar campos de `meta` (resposta de GET /api/modelo) que existem em metadados.json.

Um campo ausente aparece na tela como "undefined" e nenhum teste de backend percebe.
"""
import json
import re
import unittest
from pathlib import Path

RAIZ = Path(__file__).resolve().parents[1]
STATIC = RAIZ / "backend/src/main/resources/static"
META = json.loads((RAIZ / "backend/src/main/resources/modelo/metadados.json").read_text(encoding="utf-8"))


class FrontEndMetaTest(unittest.TestCase):
    def test_todo_campo_de_meta_usado_nas_telas_existe_nos_metadados(self):
        for arquivo in sorted(STATIC.glob("*.js")):
            usados = set(re.findall(r"\bmeta\??\.([A-Za-z_]+)", arquivo.read_text(encoding="utf-8")))
            for campo in sorted(usados):
                with self.subTest(arquivo=arquivo.name, campo=campo):
                    self.assertIn(campo, META)

    def test_telas_nao_dependem_de_texto_do_modelo_antigo(self):
        for arquivo in sorted(STATIC.glob("*.js")):
            texto = arquivo.read_text(encoding="utf-8")
            self.assertNotIn("alvo_descricao", texto, arquivo.name)
            self.assertNotIn("escores", texto, arquivo.name)


if __name__ == "__main__":
    unittest.main()
