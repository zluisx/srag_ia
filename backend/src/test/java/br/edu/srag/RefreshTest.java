package br.edu.srag;

import br.edu.srag.service.TokenService;

import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Refresh token: rotação, expiração, reuso, usuário desativado e logout. */
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT, properties={
    "spring.datasource.url=jdbc:h2:mem:refresh", "SRAG_OPERADOR_SENHA=apenas-teste-operador",
    "SRAG_GESTOR_SENHA=apenas-teste-gestor", "SRAG_OPERADOR_EMAIL=operador@teste.local",
    "SRAG_GESTOR_EMAIL=gestor@teste.local"})
class RefreshTest {
    @LocalServerPort int porta;
    @Autowired JdbcClient banco;
    final HttpClient cliente = HttpClient.newHttpClient();
    final ObjectMapper json = new ObjectMapper();

    HttpResponse<String> enviar(String metodo, String caminho, String corpo, String token) throws Exception {
        var req = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + porta + caminho)).header("Content-Type", "application/json");
        if (token != null) req.header("Authorization", "Bearer " + token);
        req.method(metodo, corpo == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(corpo));
        return cliente.send(req.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }
    JsonNode ok(HttpResponse<String> r, int status) throws Exception {
        assertEquals(status, r.statusCode(), r.body());
        return r.body().isBlank() ? null : json.readTree(r.body());
    }
    void problema(HttpResponse<String> r, int status) {
        assertEquals(status, r.statusCode(), r.body());
        assertTrue(r.headers().firstValue("Content-Type").orElse("").startsWith("application/problem+json"), r.headers().toString());
    }
    static String corpo(String refresh) { return "{\"refreshToken\":\"" + refresh + "\"}"; }
    JsonNode entrar(String email, String senha) throws Exception {
        return ok(enviar("POST", "/api/login", "{\"email\":\"" + email + "\",\"senha\":\"" + senha + "\"}", null), 200);
    }
    JsonNode operador() throws Exception { return entrar("operador@teste.local", "apenas-teste-operador"); }
    HttpResponse<String> renovar(String refresh) throws Exception { return enviar("POST", "/api/refresh", corpo(refresh), null); }
    long operacoes(String acao) {
        return banco.sql("SELECT COUNT(*) FROM operacoes_auditoria WHERE acao=?").param(acao).query(Long.class).single();
    }

    @Test void loginDevolveParERenovacaoGiraOToken() throws Exception {
        var login = operador();
        String r1 = login.get("refreshToken").asString();
        assertEquals(1800, login.get("expiraEm").asInt());
        assertEquals("OPERADOR", login.get("perfil").asString());
        assertEquals("operador@teste.local", login.get("email").asString());
        assertEquals(43, r1.length(), "256 bits em Base64 sem preenchimento");

        // só o hash vai ao banco, nunca o valor entregue ao cliente
        assertEquals(0, banco.sql("SELECT COUNT(*) FROM refresh_tokens WHERE hash=?").param(r1).query(Long.class).single());
        assertEquals(1, banco.sql("SELECT COUNT(*) FROM refresh_tokens WHERE hash=?").param(TokenService.hash(r1)).query(Long.class).single());

        long antes = operacoes("TOKEN_RENOVAR");
        // um Authorization expirado ou inválido não pode impedir a renovação
        var novo = ok(enviar("POST", "/api/refresh", corpo(r1), "token-de-acesso-expirado"), 200);
        assertNotEquals(r1, novo.get("refreshToken").asString());
        assertEquals("OPERADOR", novo.get("perfil").asString());
        assertEquals(1800, novo.get("expiraEm").asInt());
        assertEquals(antes + 1, operacoes("TOKEN_RENOVAR"));
        ok(enviar("GET", "/api/casos", null, novo.get("token").asString()), 200);

        // o antigo foi revogado e aponta o substituto
        assertNotNull(banco.sql("SELECT substituido_por FROM refresh_tokens WHERE hash=?").param(TokenService.hash(r1))
            .query(Long.class).single());
        problema(renovar(r1), 401);
    }

    @Test void tokenInvalidoOuAusenteNaoRenova() throws Exception {
        problema(renovar("valor-que-nunca-foi-emitido"), 401);
        problema(enviar("POST", "/api/refresh", "{\"refreshToken\":\"\"}", null), 400);
        problema(enviar("POST", "/api/refresh", "{}", null), 400);
        var r = enviar("POST", "/api/refresh", corpo("x".repeat(300)), null);
        problema(r, 400);
    }

    @Test void tokenExpiradoNaoRenova() throws Exception {
        String r1 = operador().get("refreshToken").asString();
        banco.sql("UPDATE refresh_tokens SET expira_em=DATEADD('HOUR',-1,CURRENT_TIMESTAMP) WHERE hash=?")
            .param(TokenService.hash(r1)).update();
        var r = renovar(r1);
        problema(r, 401);
        assertEquals(TokenService.INVALIDO, json.readTree(r.body()).get("detail").asString());
    }

    @Test void reusoDeTokenJaUsadoRevogaACadeiaInteira() throws Exception {
        String a = operador().get("refreshToken").asString();
        String b = ok(renovar(a), 200).get("refreshToken").asString();
        String c = ok(renovar(b), 200).get("refreshToken").asString();
        long antes = operacoes("TOKEN_REUSO_DETECTADO");
        problema(renovar(a), 401);              // o atacante reapresenta o primeiro
        assertEquals(antes + 1, operacoes("TOKEN_REUSO_DETECTADO"));
        problema(renovar(c), 401);              // e o token ativo legítimo também cai
    }

    @Test void usuarioDesativadoNaoRenova() throws Exception {
        var gestor = entrar("gestor@teste.local", "apenas-teste-gestor").get("token").asString();
        var criado = ok(enviar("POST", "/api/usuarios",
            "{\"email\":\"temporario@teste.local\",\"senha\":\"senha-longa-de-teste-1\",\"perfil\":\"OPERADOR\"}", gestor), 201);
        String refresh = entrar("temporario@teste.local", "senha-longa-de-teste-1").get("refreshToken").asString();
        ok(enviar("PUT", "/api/usuarios/" + criado.get("id").asLong() + "/desativar", null, gestor), 200);
        problema(renovar(refresh), 401);
        // reativar não ressuscita o token: a revogação foi gravada
        ok(enviar("PUT", "/api/usuarios/" + criado.get("id").asLong() + "/ativar", null, gestor), 200);
        problema(renovar(refresh), 401);
    }

    @Test void logoutRevogaOTokenEEhIdempotente() throws Exception {
        String r1 = operador().get("refreshToken").asString();
        long antes = operacoes("LOGOUT");
        assertEquals(204, enviar("POST", "/api/logout", corpo(r1), null).statusCode());
        assertEquals(antes + 1, operacoes("LOGOUT"));
        problema(renovar(r1), 401);
        assertEquals(204, enviar("POST", "/api/logout", corpo(r1), null).statusCode());
        assertEquals(204, enviar("POST", "/api/logout", corpo("desconhecido"), null).statusCode());
        assertEquals(antes + 1, operacoes("LOGOUT"));
        problema(enviar("POST", "/api/logout", "{}", null), 400);
    }
}
