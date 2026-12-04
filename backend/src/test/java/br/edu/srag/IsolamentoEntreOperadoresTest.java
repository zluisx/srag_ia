package br.edu.srag;



import java.net.URI;
import java.net.http.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * O operador B não pode ler, alterar, arquivar, analisar nem pedir revisão de registros do operador A
 * (referência direta insegura de objeto). Cada tentativa responde 404, como se o registro não existisse,
 * para não revelar que o identificador é de outra pessoa.
 */
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT, properties={
    "spring.datasource.url=jdbc:h2:mem:isolamento", "SRAG_OPERADOR_SENHA=apenas-teste-operador",
    "SRAG_GESTOR_SENHA=apenas-teste-gestor", "SRAG_OPERADOR_EMAIL=operador@teste.local",
    "SRAG_GESTOR_EMAIL=gestor@teste.local"})
class IsolamentoEntreOperadoresTest {
    @LocalServerPort int porta;
    final HttpClient cliente = HttpClient.newHttpClient();
    final ObjectMapper json = new ObjectMapper();

    JsonNode chamada(String metodo, String caminho, String corpo, String token, int esperado) throws Exception {
        var req = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + porta + "/api/" + caminho))
            .header("Content-Type", "application/json");
        if (token != null) req.header("Authorization", "Bearer " + token);
        req.method(metodo, corpo == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(corpo));
        var resposta = cliente.send(req.build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(esperado, resposta.statusCode(), metodo + " " + caminho + " " + resposta.body());
        return resposta.body().isBlank() ? null : json.readTree(resposta.body());
    }
    String entrar(String email, String senha) throws Exception {
        return chamada("POST", "login", "{\"email\":\"" + email + "\",\"senha\":\"" + senha + "\"}", null, 200).get("token").asString();
    }

    @Test void umOperadorNaoAcessaOsRegistrosDeOutro() throws Exception {
        String gestor = entrar("gestor@teste.local", "apenas-teste-gestor");
        chamada("POST", "usuarios", "{\"email\":\"segundo@teste.local\",\"senha\":\"senha-do-segundo-1\",\"perfil\":\"OPERADOR\"}", gestor, 201);
        String a = entrar("operador@teste.local", "apenas-teste-operador");
        String b = entrar("segundo@teste.local", "senha-do-segundo-1");

        long caso = chamada("POST", "casos", FluxoTest.FICHA, a, 201).get("id").asLong();
        long predicao = chamada("POST", "casos/" + caso + "/predicoes", null, a, 201).get("id").asLong();
        String registro = "casos/" + caso;

        // B não enxerga nada de A
        chamada("GET", registro, null, b, 404);
        chamada("PUT", registro, FluxoTest.FICHA.replace("\"idade\":4", "\"idade\":1"), b, 404);
        chamada("DELETE", registro, null, b, 404);
        chamada("POST", registro + "/predicoes", null, b, 404);
        chamada("PUT", "predicoes/" + predicao + "/revisao", null, b, 404);
        assertEquals(0, chamada("GET", "casos", null, b, 200).size(), "a lista de B não pode trazer registros de A");
        assertEquals(0, chamada("GET", "predicoes", null, b, 200).size(), "o histórico de B não pode trazer predições de A");
        assertEquals(0, chamada("GET", "predicoes?caso=" + caso, null, b, 200).size(), "filtrar pelo caso de A não revela nada");

        // As tentativas de B não alteraram nada: A continua com o registro intacto e a predição sem pedido de revisão
        assertEquals(4, chamada("GET", registro, null, a, 200).get("entrada").get("idade").asInt());
        assertFalse(chamada("GET", "predicoes?caso=" + caso, null, a, 200).get(0).get("revisao").asBoolean());
        chamada("PUT", "predicoes/" + predicao + "/revisao", null, a, 204);
    }

    @Test void semTokenOuComTokenInvalidoNadaEAcessivel() throws Exception {
        chamada("GET", "casos", null, null, 401);
        chamada("GET", "casos/1", null, "abc.def.ghi", 401);
        chamada("POST", "casos", FluxoTest.FICHA, null, 401);
        chamada("GET", "predicoes", null, "token-invalido", 401);
    }
}
