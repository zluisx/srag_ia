package br.edu.srag;



import java.net.URI;
import java.net.http.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import tools.jackson.databind.ObjectMapper;

/** Limite geral de requisições com valores pequenos, para provar o 429 sem esperar. */
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT, properties={
    "spring.datasource.url=jdbc:h2:mem:limites", "SRAG_OPERADOR_SENHA=apenas-teste-operador",
    "SRAG_GESTOR_SENHA=apenas-teste-gestor", "SRAG_OPERADOR_EMAIL=operador@teste.local",
    "SRAG_GESTOR_EMAIL=gestor@teste.local", "srag.rate.limit=8", "srag.rate.janela-segundos=60"})
class LimitesTest {
    @LocalServerPort int porta;
    final HttpClient cliente = HttpClient.newHttpClient();

    HttpResponse<String> get(String caminho, String token, String... cabecalhos) throws Exception {
        var req = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + porta + caminho)).GET();
        if (token != null) req.header("Authorization", "Bearer " + token);
        for (int i = 0; i < cabecalhos.length; i += 2) req.header(cabecalhos[i], cabecalhos[i + 1]);
        return cliente.send(req.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test void excedeuOLimiteResponde429ComRetryAfterEFormatoPadrao() throws Exception {
        var login = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + porta + "/api/login"))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString("{\"email\":\"operador@teste.local\",\"senha\":\"apenas-teste-operador\"}")).build();
        var entrada = cliente.send(login, HttpResponse.BodyHandlers.ofString());
        assertEquals(200, entrada.statusCode(), entrada.body());
        String token = new ObjectMapper().readTree(entrada.body()).get("token").asString();

        int liberadas = 0;
        HttpResponse<String> recusada = null;
        for (int i = 0; i < 30 && recusada == null; i++) {
            // o X-Forwarded-For forjado não pode furar o limite, porque não há proxy confiável configurado
            var r = get("/api/modelo", token, "X-Forwarded-For", "10.0.0." + i);
            if (r.statusCode() == 429) recusada = r; else { assertEquals(200, r.statusCode()); liberadas++; }
        }
        assertNotNull(recusada, "deveria ter chegado ao limite");
        assertTrue(liberadas <= 8, "liberadas=" + liberadas);
        assertTrue(liberadas >= 5, "liberadas=" + liberadas);
        assertTrue(recusada.headers().firstValue("Content-Type").orElse("").startsWith("application/problem+json"));
        long espera = Long.parseLong(recusada.headers().firstValue("Retry-After").orElseThrow());
        assertTrue(espera >= 1 && espera <= 60, "Retry-After=" + espera);
        var corpo = new ObjectMapper().readTree(recusada.body());
        assertEquals(429, corpo.get("status").asInt());
        assertEquals("Muitas tentativas", corpo.get("title").asString());
        assertTrue(corpo.get("detail").asString().contains("segundos"));
        assertEquals("/api/modelo", corpo.get("instance").asString());

        // sem token a chamada também é limitada por IP, e fora de /api nada é limitado
        assertEquals(429, get("/api/modelo", null).statusCode());
        assertEquals(200, get("/", null).statusCode());
    }
}
