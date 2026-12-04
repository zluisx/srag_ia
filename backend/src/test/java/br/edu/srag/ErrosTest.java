package br.edu.srag;



import java.net.URI;
import java.net.http.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT, properties={
    "spring.datasource.url=jdbc:h2:mem:erros", "SRAG_OPERADOR_SENHA=apenas-teste-operador",
    "SRAG_GESTOR_SENHA=apenas-teste-gestor", "SRAG_OPERADOR_EMAIL=operador@teste.local",
    "SRAG_GESTOR_EMAIL=gestor@teste.local"})
class ErrosTest {
    @LocalServerPort int porta;
    final HttpClient cliente = HttpClient.newHttpClient();
    final ObjectMapper json = new ObjectMapper();
    static final String FICHA = """
        {"idade":4,"sinais":{"DISPNEIA":"1","DESC_RESP":"1","SATURACAO":"2","FEBRE":"1","TOSSE":"1","FADIGA":"9"},"comorbidades":{"PUERPERA":"2","CARDIOPATI":"1","HEMATOLOGI":"2","SIND_DOWN":"2","HEPATICA":"2","ASMA":"2","DIABETES":"1","NEUROLOGIC":"2","PNEUMOPATI":"2","IMUNODEPRE":"2","RENAL":"2","OBESIDADE":"9"}}
        """;
    static final String[] INGLES = {"Invalid","Failed","Required","Bad","Unsupported","Method","Internal","Request",
        "Unauthorized","Forbidden","Not"};

    HttpResponse<String> enviar(String metodo, String caminho, String corpo, String token) throws Exception {
        var req = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + porta + caminho))
            .header("Content-Type", "application/json");
        if (token != null) req.header("Authorization", "Bearer " + token);
        req.method(metodo, corpo == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(corpo));
        return cliente.send(req.build(), HttpResponse.BodyHandlers.ofString());
    }
    /** Confere status, tipo problem+json e campos do RFC 7807 em português. */
    JsonNode problema(HttpResponse<String> r, int status, String titulo) throws Exception {
        assertEquals(status, r.statusCode(), r.body());
        assertTrue(r.headers().firstValue("Content-Type").orElse("").startsWith("application/problem+json"), r.headers().toString());
        var p = json.readTree(r.body());
        assertEquals(status, p.get("status").asInt());
        assertEquals(titulo, p.get("title").asString());
        var detalhe = p.get("detail").asString();
        assertFalse(detalhe.isBlank());
        for (var palavra : INGLES) assertFalse(detalhe.startsWith(palavra), detalhe);
        assertNotNull(p.get("instance"), r.body());
        return p;
    }
    String entrar(String perfil) throws Exception {
        var r = enviar("POST", "/api/login", "{\"email\":\"" + perfil + "@teste.local\",\"senha\":\"apenas-teste-" + perfil + "\"}", null);
        assertEquals(200, r.statusCode(), r.body());
        return json.readTree(r.body()).get("token").asString();
    }

    @Test void semTokenOuComTokenInvalidoResponde401EmJson() throws Exception {
        var p = problema(enviar("GET", "/api/casos", null, null), 401, "Autenticação necessária");
        assertEquals("/api/casos", p.get("instance").asString());
        var r = enviar("GET", "/api/casos", null, "token.invalido.qualquer");
        problema(r, 401, "Autenticação necessária");
        assertEquals("Bearer", r.headers().firstValue("WWW-Authenticate").orElse(""));
    }

    @Test void perfilInsuficienteResponde403EmJson() throws Exception {
        var p = problema(enviar("GET", "/api/auditoria", null, entrar("operador")), 403, "Acesso negado");
        assertEquals("/api/auditoria", p.get("instance").asString());
    }

    @Test void validacaoDoLoginListaCamposEMotivosEmPortugues() throws Exception {
        var p = problema(enviar("POST", "/api/login", "{\"email\":\"nao-e-email\",\"senha\":\"\"}", null),
            400, "Requisição inválida");
        var erros = p.get("erros");
        assertEquals(2, erros.size());
        boolean email = false, senha = false;
        for (var e : erros) {
            var motivo = e.get("motivo").asString();
            assertFalse(motivo.isBlank());
            if (e.get("campo").asString().equals("email")) { email = true; assertEquals("Informe um e-mail válido.", motivo); }
            if (e.get("campo").asString().equals("senha")) { senha = true; assertEquals("Informe a senha.", motivo); }
        }
        assertTrue(email && senha, erros.toString());
        assertTrue(p.get("detail").asString().contains("email"));
    }

    @Test void corpoMalformadoEParametroInvalidoResponde400() throws Exception {
        problema(enviar("POST", "/api/login", "{nao e json", null), 400, "Requisição inválida");
        String token = entrar("operador");
        problema(enviar("POST", "/api/casos", "{\"idade\":4,\"campoExtra\":1}", token), 400, "Requisição inválida");
        problema(enviar("POST", "/api/casos", FICHA.replace("\"idade\":4", "\"idade\":9"), token), 400, "Requisição inválida");
        problema(enviar("GET", "/api/casos/abc", null, token), 400, "Requisição inválida");
        problema(enviar("GET", "/api/predicoes?caso=xyz", null, token), 400, "Requisição inválida");
        problema(enviar("GET", "/api/auditoria?inicio=ontem", null, entrar("gestor")), 400, "Requisição inválida");
        problema(enviar("GET", "/api/auditoria?faixa=Enorme", null, entrar("gestor")), 400, "Requisição inválida");
    }

    @Test void inexistenteEMetodoOuRotaInvalidosRespondem404E405() throws Exception {
        String token = entrar("operador");
        problema(enviar("GET", "/api/casos/999999", null, token), 404, "Recurso não encontrado");
        problema(enviar("PUT", "/api/predicoes/999999/revisao", null, token), 404, "Recurso não encontrado");
        problema(enviar("GET", "/api/rota-inexistente", null, token), 404, "Recurso não encontrado");
        problema(enviar("PATCH", "/api/casos", null, token), 405, "Método não permitido");
    }

    @Test void registroArquivadoResponde409AoEditarExcluirOuPrever() throws Exception {
        String token = entrar("operador");
        var criado = enviar("POST", "/api/casos", FICHA, token);
        assertEquals(201, criado.statusCode(), criado.body());
        String caso = "/api/casos/" + json.readTree(criado.body()).get("id").asLong();
        assertEquals(204, enviar("DELETE", caso, null, token).statusCode());

        var edicao = problema(enviar("PUT", caso, FICHA, token), 409, "Conflito de estado");
        assertEquals(caso, edicao.get("instance").asString());
        problema(enviar("DELETE", caso, null, token), 409, "Conflito de estado");
        problema(enviar("POST", caso + "/predicoes", null, token), 409, "Conflito de estado");
        // Consulta de registro arquivado segue como 404, e o de outro usuário não vaza como 409.
        problema(enviar("GET", caso, null, token), 404, "Recurso não encontrado");
        problema(enviar("PUT", caso, FICHA, entrar("gestor")), 404, "Recurso não encontrado");
    }

    @Test void loginInvalidoResponde401EBloqueioResponde429EmJson() throws Exception {
        String corpo = "{\"email\":\"bloqueado@teste.local\",\"senha\":\"senha-errada\"}";
        var p = problema(enviar("POST", "/api/login", corpo, null), 401, "Autenticação necessária");
        assertEquals("E-mail ou senha inválidos.", p.get("detail").asString());
        for (int i = 0; i < 4; i++) assertEquals(401, enviar("POST", "/api/login", corpo, null).statusCode());
        problema(enviar("POST", "/api/login", corpo, null), 429, "Muitas tentativas");
    }

    @Test void documentacaoOpenApiDescreveErrosExemplosESeguranca() throws Exception {
        var r = enviar("GET", "/v3/api-docs", null, null);
        assertEquals(200, r.statusCode());
        var doc = json.readTree(r.body());
        assertEquals("1.0.0", doc.get("info").get("version").asString());
        assertEquals("bearer", doc.get("components").get("securitySchemes").get("jwt").get("scheme").asString());
        var login = doc.get("paths").get("/api/login").get("post");
        assertTrue(login.get("security") == null || login.get("security").isEmpty(), "login deve ser público");
        for (var codigo : new String[]{"200", "400", "401", "429"}) assertNotNull(login.get("responses").get(codigo), codigo);
        var editar = doc.get("paths").get("/api/casos/{id}").get("put");
        for (var codigo : new String[]{"200", "400", "401", "404", "409"}) assertNotNull(editar.get("responses").get(codigo), codigo);
        assertNotNull(editar.get("responses").get("409").get("content").get("application/problem+json").get("examples"));
        assertEquals("Identificador do registro (caso), retornado na criação.", editar.get("parameters").get(0).get("description").asString());
        assertFalse(editar.get("security").isEmpty());
        assertNotNull(doc.get("paths").get("/api/auditoria").get("get").get("responses").get("403"));
        assertNotNull(doc.get("paths").get("/api/casos").get("post").get("responses").get("201"));
        assertNotNull(doc.get("paths").get("/api/casos/{id}").get("delete").get("responses").get("204"));
    }
}
