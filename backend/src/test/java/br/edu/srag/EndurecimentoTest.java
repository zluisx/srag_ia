package br.edu.srag;

import br.edu.srag.config.Limites;
import br.edu.srag.service.SessaoService;

import java.net.URI;
import java.net.http.*;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

/** Endurecimento: teto de memória nos controles de abuso e Content-Security-Policy. */
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT, properties={
    "spring.datasource.url=jdbc:h2:mem:endurecimento", "SRAG_OPERADOR_SENHA=apenas-teste-operador",
    "SRAG_GESTOR_SENHA=apenas-teste-gestor", "SRAG_OPERADOR_EMAIL=operador@teste.local",
    "SRAG_GESTOR_EMAIL=gestor@teste.local"})
class EndurecimentoTest {
    @LocalServerPort int porta;
    final HttpClient cliente = HttpClient.newHttpClient();

    HttpResponse<String> get(String caminho) throws Exception {
        return cliente.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + porta + caminho)).GET().build(),
            HttpResponse.BodyHandlers.ofString());
    }

    @Test void podaDoMapaDeFalhasRespeitaOTetoEPreservaOsRegistrosRecentes() {
        var mapa = new ConcurrentHashMap<String, long[]>();
        for (int i = 0; i < 100; i++) mapa.put("e" + i, new long[]{1, 1_000 + i});
        SessaoService.podarFalhas(mapa, 1_200, 100);
        assertTrue(mapa.size() <= 90, "deve liberar espaço quando o teto é atingido: " + mapa.size());
        assertTrue(mapa.containsKey("e99"), "o registro mais recente deve permanecer");
        assertFalse(mapa.containsKey("e0"), "o mais antigo deve sair");
    }

    @Test void podaDescartaPrimeiroOsRegistrosExpirados() {
        var mapa = new ConcurrentHashMap<String, long[]>();
        for (int i = 0; i < 10; i++) mapa.put("velho" + i, new long[]{5, 0});
        mapa.put("ativo", new long[]{5, 10 * 60_000L});
        SessaoService.podarFalhas(mapa, 11 * 60_000L, 11);
        assertEquals(1, mapa.size());
        assertTrue(mapa.containsKey("ativo"), "um bloqueio ainda vigente não pode ser perdido");
    }

    @Test void bloqueioPorOrigemNaoTrancaAContaParaOutrosEnderecos() {
        var origem = new ConcurrentHashMap<String, long[]>();
        var conta = new ConcurrentHashMap<String, long[]>();
        long t = 1_000;
        for (int i = 0; i < 5; i++) {
            SessaoService.registrarFalha(origem, "gestor@x|1.1.1.1", t + i);
            SessaoService.registrarFalha(conta, "gestor@x", t + i);
        }
        assertTrue(SessaoService.bloqueado(origem, "gestor@x|1.1.1.1", 5, t + 10), "o endereço que errou fica bloqueado");
        assertFalse(SessaoService.bloqueado(origem, "gestor@x|2.2.2.2", 5, t + 10), "outro endereço continua entrando");
        assertFalse(SessaoService.bloqueado(conta, "gestor@x", 30, t + 10), "5 falhas não bloqueiam a conta inteira");
    }

    @Test void muitasFalhasDeEnderecosDiferentesBloqueiamAConta() {
        var conta = new ConcurrentHashMap<String, long[]>();
        long t = 1_000;
        for (int i = 0; i < 30; i++) SessaoService.registrarFalha(conta, "gestor@x", t + i);
        assertTrue(SessaoService.bloqueado(conta, "gestor@x", 30, t + 100));
        assertFalse(SessaoService.bloqueado(conta, "gestor@x", 30, t + 6 * 60_000L), "o bloqueio expira depois de 5 minutos");
    }

    @Test void contagemRecomecaDepoisDoTempoDeBloqueio() {
        var mapa = new ConcurrentHashMap<String, long[]>();
        for (int i = 0; i < 4; i++) SessaoService.registrarFalha(mapa, "a|ip", 1_000 + i);
        SessaoService.registrarFalha(mapa, "a|ip", 1_000 + 6 * 60_000L);
        assertFalse(SessaoService.bloqueado(mapa, "a|ip", 5, 1_000 + 6 * 60_000L), "falhas antigas não somam com a nova");
    }

    @Test void podaNaoFazNadaAbaixoDoTeto() {
        var mapa = new ConcurrentHashMap<String, long[]>();
        mapa.put("a", new long[]{1, 0});
        SessaoService.podarFalhas(mapa, 99_999_999L, 10);
        assertEquals(1, mapa.size());
    }

    @Test void limitadorNaoReiniciaTodosOsLimitesAoAtingirOTetoDeChaves() {
        var limites = new Limites(2, 3600, false, null);
        long base = 1_000_000L;
        String ultima = "chave-0";
        for (int i = 0; i < 100_000 + 500; i++) {
            ultima = "chave-" + i;
            assertEquals(0, limites.consumir(ultima, base + i));
        }
        // A última chave já gastou uma das duas fichas. Se tudo tivesse sido zerado, as duas passariam.
        long agora = base + 100_500;
        assertEquals(0, limites.consumir(ultima, agora));
        assertTrue(limites.consumir(ultima, agora) > 0, "o estado da chave recente deve ter sido preservado");
    }

    @Test void aplicacaoEnviaCspRestritivaEOSwaggerFicaDeFora() throws Exception {
        var pagina = get("/");
        assertEquals(200, pagina.statusCode());
        String csp = pagina.headers().firstValue("Content-Security-Policy").orElse("");
        assertTrue(csp.contains("default-src 'self'") && csp.contains("frame-ancestors 'none'")
            && csp.contains("object-src 'none'"), csp);
        assertFalse(csp.contains("unsafe-inline"), "a política não pode liberar scripts ou estilos inline");
        assertTrue(get("/api/login").headers().firstValue("Content-Security-Policy").isPresent());
        assertTrue(get("/v3/api-docs").headers().firstValue("Content-Security-Policy").isEmpty(),
            "a documentação OpenAPI/Swagger depende de inline e fica fora da política");
    }

    @Test void paginaEFonteSaoServidasLocalmente() throws Exception {
        assertEquals(200, get("/fonts/figtree-latin.woff2").statusCode());
        assertFalse(get("/style.css").body().contains("fonts.googleapis.com"), "nenhuma fonte externa");
        assertFalse(get("/").body().contains("fonts.googleapis.com"), "nenhuma fonte externa");
    }
}
