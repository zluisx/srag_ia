package br.edu.srag;



import java.net.URI;
import java.net.http.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import tools.jackson.databind.ObjectMapper;

/** A API valida tipos: texto no lugar de número, ou número no lugar de texto, é recusado em vez de convertido. */
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT, properties={
    "spring.datasource.url=jdbc:h2:mem:tipos", "SRAG_OPERADOR_SENHA=apenas-teste-operador",
    "SRAG_GESTOR_SENHA=apenas-teste-gestor", "SRAG_OPERADOR_EMAIL=operador@teste.local",
    "SRAG_GESTOR_EMAIL=gestor@teste.local"})
class TiposEstritosTest {
    @LocalServerPort int porta;
    final HttpClient cliente = HttpClient.newHttpClient();
    final ObjectMapper json = new ObjectMapper();

    HttpResponse<String> enviar(String metodo, String caminho, String corpo, String token) throws Exception {
        var req = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + porta + "/api/" + caminho)).header("Content-Type", "application/json");
        if (token != null) req.header("Authorization", "Bearer " + token);
        req.method(metodo, corpo == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(corpo));
        return cliente.send(req.build(), HttpResponse.BodyHandlers.ofString());
    }
    String entrar() throws Exception {
        var r = enviar("POST", "login", "{\"email\":\"operador@teste.local\",\"senha\":\"apenas-teste-operador\"}", null);
        return json.readTree(r.body()).get("token").asString();
    }

    @Test void idadeComoTextoEhRecusada() throws Exception {
        var r = enviar("POST", "casos", FluxoTest.FICHA.replace("\"idade\":4", "\"idade\":\"4\""), entrar());
        assertEquals(400, r.statusCode(), r.body());
        assertTrue(r.body().contains("detail"), "erro padronizado");
    }

    @Test void sinalComoNumeroEhRecusado() throws Exception {
        var r = enviar("POST", "casos", FluxoTest.FICHA.replace("\"FEBRE\":\"1\"", "\"FEBRE\":1"), entrar());
        assertEquals(400, r.statusCode(), r.body());
    }

    @Test void comorbidadeComoNumeroEhRecusada() throws Exception {
        var r = enviar("POST", "casos", FluxoTest.FICHA.replace("\"ASMA\":\"2\"", "\"ASMA\":2"), entrar());
        assertEquals(400, r.statusCode(), r.body());
    }

    @Test void fichaComTiposCorretosContinuaAceita() throws Exception {
        assertEquals(201, enviar("POST", "casos", FluxoTest.FICHA, entrar()).statusCode());
    }

    @Test void loginComSenhaNumericaEhRecusado() throws Exception {
        assertEquals(400, enviar("POST", "login", "{\"email\":\"operador@teste.local\",\"senha\":123456}", null).statusCode());
    }
}
