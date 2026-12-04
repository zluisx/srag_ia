package br.edu.srag;



import java.net.URI;
import java.net.http.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

/** O refresh é público, então tem limite próprio por IP, mais estrito que o geral. */
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT, properties={
    "spring.datasource.url=jdbc:h2:mem:refreshlimite", "SRAG_OPERADOR_SENHA=apenas-teste-operador",
    "SRAG_OPERADOR_EMAIL=operador@teste.local", "srag.refresh.limite=5"})
class RefreshLimiteTest {
    @LocalServerPort int porta;
    final HttpClient cliente = HttpClient.newHttpClient();

    @Test void renovacaoTemLimiteProprioComRetryAfter() throws Exception {
        HttpResponse<String> recusada = null;
        int liberadas = 0;
        for (int i = 0; i < 20 && recusada == null; i++) {
            var req = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + porta + "/api/refresh"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"refreshToken\":\"valor-invalido-" + i + "\"}")).build();
            var r = cliente.send(req, HttpResponse.BodyHandlers.ofString());
            if (r.statusCode() == 429) recusada = r; else { assertEquals(401, r.statusCode(), r.body()); liberadas++; }
        }
        assertNotNull(recusada, "deveria recusar depois de 5 tentativas na janela");
        assertEquals(5, liberadas);
        assertTrue(recusada.headers().firstValue("Content-Type").orElse("").startsWith("application/problem+json"));
        assertTrue(Long.parseLong(recusada.headers().firstValue("Retry-After").orElseThrow()) >= 1);
    }
}
