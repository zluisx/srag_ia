package br.edu.srag;

import br.edu.srag.config.Limites;
import br.edu.srag.controller.AuditoriaController;
import br.edu.srag.excecao.Erros;
import br.edu.srag.util.Paginacao;

import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import tools.jackson.databind.ObjectMapper;

/** Testes rápidos, sem subir o servidor: células do CSV, parâmetros de paginação e balde de fichas. */
class UnidadesTest {
    @Test void celulaNeutralizaFormulasEEscapaAspas() {
        assertEquals("'=1+1", AuditoriaController.celula("=1+1"));
        assertEquals("'+55", AuditoriaController.celula("+55"));
        assertEquals("'-2", AuditoriaController.celula("-2"));
        assertEquals("'@soma", AuditoriaController.celula("@soma"));
        assertEquals("'\tcmd", AuditoriaController.celula("\tcmd").replace("\"", ""));
        assertEquals("\"diz \"\"oi\"\"\"", AuditoriaController.celula("diz \"oi\""));
        assertEquals("\"a;b\"", AuditoriaController.celula("a;b"));
        assertEquals("\"=x;y\"".replace("\"=", "\"'="), AuditoriaController.celula("=x;y"));
        assertEquals("normal", AuditoriaController.celula("normal"));
        assertEquals("", AuditoriaController.celula(null));
        assertEquals("", AuditoriaController.celula(""));
    }

    static final Map<String, String> CAMPOS = Map.of("id", "p.id", "instante", "p.instante");

    @Test void paginacaoAceitaSoCamposDaListaFixa() {
        var padrao = Paginacao.pedido(null, null, null, CAMPOS, "id");
        assertFalse(padrao.paginado());
        assertEquals(500, padrao.limite());
        assertEquals(0, padrao.deslocamento());
        assertEquals(" ORDER BY p.id DESC", padrao.ordem("p.id"));

        var pagina = Paginacao.pedido(2, 50, "instante,asc", CAMPOS, "id");
        assertTrue(pagina.paginado());
        assertEquals(50, pagina.limite());
        assertEquals(100, pagina.deslocamento());
        assertEquals(" ORDER BY p.instante ASC, p.id DESC", pagina.ordem("p.id"));
        assertEquals(20, Paginacao.pedido(0, null, null, CAMPOS, "id").size());
        assertEquals(200, Paginacao.pedido(0, 200, null, CAMPOS, "id").size());

        assertThrows(Erros.Invalido.class, () -> Paginacao.pedido(-1, 10, null, CAMPOS, "id"));
        assertThrows(Erros.Invalido.class, () -> Paginacao.pedido(0, 201, null, CAMPOS, "id"));
        assertThrows(Erros.Invalido.class, () -> Paginacao.pedido(0, 0, null, CAMPOS, "id"));
        assertThrows(Erros.Invalido.class, () -> Paginacao.pedido(null, null, "senha", CAMPOS, "id"));
        assertThrows(Erros.Invalido.class, () -> Paginacao.pedido(null, null, "id; DROP TABLE casos", CAMPOS, "id"));
        assertThrows(Erros.Invalido.class, () -> Paginacao.pedido(null, null, "id,sideways", CAMPOS, "id"));
    }

    @Test void baldeDeFichasLimitaEReabastece() {
        var limites = new Limites(3, 60, false, new ObjectMapper());
        long t = 1_000_000;
        assertEquals(0, limites.consumir("a", t));
        assertEquals(0, limites.consumir("a", t));
        assertEquals(0, limites.consumir("a", t));
        long espera = limites.consumir("a", t);
        assertTrue(espera >= 1 && espera <= 20, "espera=" + espera);
        assertEquals(0, limites.consumir("b", t), "outra chave tem o próprio balde");
        assertEquals(0, limites.consumir("a", t + 21_000), "passados 20 s volta uma ficha");
        assertTrue(limites.consumir("a", t + 21_000) > 0);
        assertEquals(0, new Limites(0, 60, false, new ObjectMapper()).consumir("a", t), "limite 0 desliga");
    }
}
