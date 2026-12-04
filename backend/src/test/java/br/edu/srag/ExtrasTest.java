package br.edu.srag;

import br.edu.srag.config.Caches;
import br.edu.srag.util.Paginacao;

import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.cache.CacheManager;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Extras do back-end: auditoria de operações, paginação, painel, exportação CSV, usuários e cache. */
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT, properties={
    "spring.datasource.url=jdbc:h2:mem:extras", "SRAG_OPERADOR_SENHA=apenas-teste-operador",
    "SRAG_GESTOR_SENHA=apenas-teste-gestor", "SRAG_OPERADOR_EMAIL=operador@teste.local",
    "SRAG_GESTOR_EMAIL=gestor@teste.local"})
class ExtrasTest {
    @LocalServerPort int porta;
    @Autowired CacheManager caches;
    @Autowired JdbcClient banco;
    final HttpClient cliente = HttpClient.newHttpClient();
    final ObjectMapper json = new ObjectMapper();
    static final String FICHA = """
        {"idade":4,"sinais":{"DISPNEIA":"1","DESC_RESP":"1","SATURACAO":"2","FEBRE":"1","TOSSE":"1","FADIGA":"9"},"comorbidades":{"PUERPERA":"2","CARDIOPATI":"1","HEMATOLOGI":"2","SIND_DOWN":"2","HEPATICA":"2","ASMA":"2","DIABETES":"1","NEUROLOGIC":"2","PNEUMOPATI":"2","IMUNODEPRE":"2","RENAL":"2","OBESIDADE":"9"}}
        """;
    static final String SENHA_NOVA = "senha-longa-de-teste-1";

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
    JsonNode chamar(String metodo, String caminho, String corpo, String token, int status) throws Exception {
        return ok(enviar(metodo, caminho, corpo, token), status);
    }
    void problema(HttpResponse<String> r, int status) {
        assertEquals(status, r.statusCode(), r.body());
        assertTrue(r.headers().firstValue("Content-Type").orElse("").startsWith("application/problem+json"), r.headers().toString());
    }
    String entrar(String email, String senha) throws Exception {
        return chamar("POST", "/api/login", "{\"email\":\"" + email + "\",\"senha\":\"" + senha + "\"}", null, 200).get("token").asString();
    }
    String operador() throws Exception { return entrar("operador@teste.local", "apenas-teste-operador"); }
    String gestor() throws Exception { return entrar("gestor@teste.local", "apenas-teste-gestor"); }
    long novoCaso(String token) throws Exception { return chamar("POST", "/api/casos", FICHA, token, 201).get("id").asLong(); }
    long novaPredicao(String token) throws Exception {
        return chamar("POST", "/api/casos/" + novoCaso(token) + "/predicoes", null, token, 201).get("id").asLong();
    }
    long criarUsuario(String gestor, String email, String perfil) throws Exception {
        return chamar("POST", "/api/usuarios", "{\"email\":\"" + email + "\",\"senha\":\"" + SENHA_NOVA + "\",\"perfil\":\"" + perfil + "\"}",
            gestor, 201).get("id").asLong();
    }
    long idDe(String gestor, String email) throws Exception {
        for (var u : chamar("GET", "/api/usuarios", null, gestor, 200)) if (u.get("email").asString().equals(email)) return u.get("id").asLong();
        throw new AssertionError("usuário não encontrado: " + email);
    }

    // Auditoria de operações

    @Test void trilhaRegistraOperacoesELoginsSemSegredosEExigeGestor() throws Exception {
        enviar("POST", "/api/login", "{\"email\":\"operador@teste.local\",\"senha\":\"senha-errada-secreta\"}", null);
        String op = operador(), gestor = gestor();
        long caso = novoCaso(op);
        chamar("PUT", "/api/casos/" + caso, FICHA, op, 200);
        long predicao = chamar("POST", "/api/casos/" + caso + "/predicoes", null, op, 201).get("id").asLong();
        chamar("PUT", "/api/predicoes/" + predicao + "/revisao", null, op, 204);
        chamar("DELETE", "/api/casos/" + caso, null, op, 204);

        var corpo = enviar("GET", "/api/auditoria/operacoes?size=200", null, gestor);
        var lista = ok(corpo, 200);
        var acoes = new java.util.HashSet<String>();
        for (var o : lista) acoes.add(o.get("acao").asString());
        for (var esperada : new String[]{"LOGIN_OK", "LOGIN_FALHA", "CASO_CRIAR", "CASO_EDITAR", "CASO_ARQUIVAR", "PREDICAO_CRIAR", "REVISAO_SOLICITAR"})
            assertTrue(acoes.contains(esperada), esperada + " " + acoes);
        assertFalse(corpo.body().contains("senha-errada-secreta"));
        assertFalse(corpo.body().contains("apenas-teste"));
        assertFalse(corpo.body().contains("$2a$"));
        assertEquals("200", corpo.headers().firstValue("X-Size").orElse(""));

        var criar = chamar("GET", "/api/auditoria/operacoes?acao=CASO_CRIAR&usuario=operador@teste.local", null, gestor, 200);
        assertTrue(criar.size() >= 1);
        for (var o : criar) { assertEquals("CASO_CRIAR", o.get("acao").asString()); assertEquals("operador@teste.local", o.get("usuario").asString()); }
        assertEquals(0, chamar("GET", "/api/auditoria/operacoes?fim=2020-01-01", null, gestor, 200).size());

        // Exclusão lógica: a linha continua no banco, com data e autor do arquivamento.
        var linha = banco.sql("SELECT excluido, excluido_em, excluido_por FROM casos WHERE id=?").param(caso)
            .query((rs, i) -> new Object[]{rs.getBoolean(1), rs.getObject(2), rs.getObject(3)}).single();
        assertEquals(true, linha[0]);
        assertNotNull(linha[1]);
        assertNotNull(linha[2]);
    }

    @Test void trilhaDeOperacoesRecusaEntradasInvalidasEPerfisIndevidos() throws Exception {
        String gestor = gestor();
        problema(enviar("GET", "/api/auditoria/operacoes", null, null), 401);
        problema(enviar("GET", "/api/auditoria/operacoes", null, operador()), 403);
        problema(enviar("GET", "/api/auditoria/operacoes?acao=APAGAR_TUDO", null, gestor), 400);
        problema(enviar("GET", "/api/auditoria/operacoes?entidade=X", null, gestor), 400);
        problema(enviar("GET", "/api/auditoria/operacoes?inicio=2026-12-01&fim=2026-11-01", null, gestor), 400);
        problema(enviar("GET", "/api/auditoria/operacoes?sort=senha", null, gestor), 400);
        problema(enviar("PUT", "/api/auditoria/operacoes", "{}", gestor), 405);
        problema(enviar("DELETE", "/api/auditoria/operacoes", null, gestor), 405);
    }

    // Paginação e filtros

    @Test void paginacaoOpcionalMantemArrayECabecalhos() throws Exception {
        String op = operador();
        for (int i = 0; i < 3; i++) novoCaso(op);
        var padrao = enviar("GET", "/api/casos", null, op);
        assertTrue(ok(padrao, 200).isArray());
        assertTrue(padrao.headers().firstValue("X-Total-Count").isEmpty());

        var primeira = enviar("GET", "/api/casos?page=0&size=2&sort=id,asc", null, op);
        var itens = ok(primeira, 200);
        assertEquals(2, itens.size());
        assertTrue(itens.get(0).get("id").asLong() < itens.get(1).get("id").asLong());
        assertEquals("0", primeira.headers().firstValue("X-Page").orElse(""));
        assertEquals("2", primeira.headers().firstValue("X-Size").orElse(""));
        long total = Long.parseLong(primeira.headers().firstValue("X-Total-Count").orElseThrow());
        assertTrue(total >= 3);
        var ultima = ok(enviar("GET", "/api/casos?page=" + ((total - 1) / 2) + "&size=2", null, op), 200);
        assertTrue(ultima.size() >= 1 && ultima.size() <= 2);
        assertEquals(0, ok(enviar("GET", "/api/casos?page=999999&size=2", null, op), 200).size());
        assertTrue(ok(enviar("GET", "/api/casos?size=1", null, op), 200).size() == 1);

        for (var invalido : new String[]{"page=-1", "size=0", "size=201", "size=abc", "page=1.5", "sort=entrada", "sort=id;DROP", "sort=id,up", "sort=id,asc,x",
                                                "page=10737419&size=200", "page=21474837&size=200", "page=2147483647&size=200"})
            problema(enviar("GET", "/api/casos?" + invalido, null, op), 400);
        problema(enviar("GET", "/api/casos?page=0", null, null), 401);
    }

    @Test void historicoTemFiltrosEPaginacaoEOperadorSoVeAsProprias() throws Exception {
        String op = operador(), gestor = gestor();
        novaPredicao(op);
        novaPredicao(op);
        novaPredicao(gestor);
        var pagina = enviar("GET", "/api/predicoes?page=0&size=1&sort=instante,desc", null, op);
        assertEquals(1, ok(pagina, 200).size());
        assertTrue(Long.parseLong(pagina.headers().firstValue("X-Total-Count").orElseThrow()) >= 2);
        for (var p : chamar("GET", "/api/predicoes", null, op, 200)) assertEquals("operador@teste.local", p.get("usuario").asString());
        assertEquals(0, chamar("GET", "/api/predicoes?email=gestor@teste.local", null, op, 200).size());
        assertTrue(chamar("GET", "/api/predicoes?email=operador@teste.local", null, op, 200).size() >= 2);
        String hoje = LocalDate.now(Paginacao.ZONA).toString();
        assertTrue(chamar("GET", "/api/predicoes?inicio=" + hoje + "&fim=" + hoje, null, op, 200).size() >= 2);
        assertEquals(0, chamar("GET", "/api/predicoes?fim=2020-01-01", null, op, 200).size());
        var porFaixa = chamar("GET", "/api/predicoes", null, op, 200).get(0).get("resultado").get("faixa").asString();
        for (var p : chamar("GET", "/api/predicoes?faixa=" + java.net.URLEncoder.encode(porFaixa, StandardCharsets.UTF_8), null, op, 200))
            assertEquals(porFaixa, p.get("resultado").get("faixa").asString());
        problema(enviar("GET", "/api/predicoes?faixa=Enorme", null, op), 400);
        problema(enviar("GET", "/api/predicoes?inicio=2026-12-01&fim=2026-11-01", null, op), 400);
        problema(enviar("GET", "/api/predicoes?sort=resultado", null, op), 400);
        // datas fora do intervalo aceito dão 400, e não 500
        for (var extremo : new String[]{"fim=%2B999999999-12-31", "inicio=-999999999-01-01", "inicio=1899-12-31", "fim=2101-01-01"}) {
            problema(enviar("GET", "/api/predicoes?" + extremo, null, op), 400);
            problema(enviar("GET", "/api/auditoria?" + extremo, null, gestor), 400);
            problema(enviar("GET", "/api/dashboard?" + extremo, null, gestor), 400);
        }
        // auditoria do gestor: todas as predições, paginadas
        var todas = enviar("GET", "/api/auditoria?page=0&size=2", null, gestor);
        assertEquals(2, ok(todas, 200).size());
        assertTrue(Long.parseLong(todas.headers().firstValue("X-Total-Count").orElseThrow()) >= 3);
        problema(enviar("GET", "/api/auditoria?page=0&size=2", null, op), 403);
    }

    // Painel

    @Test void painelAgregaPorFaixaUsuarioEDiaEInvalidaOCacheAoPrever() throws Exception {
        String op = operador(), gestor = gestor();
        problema(enviar("GET", "/api/dashboard", null, null), 401);
        problema(enviar("GET", "/api/dashboard", null, op), 403);
        problema(enviar("GET", "/api/dashboard?inicio=2026-12-01&fim=2026-11-01", null, gestor), 400);
        problema(enviar("GET", "/api/dashboard?inicio=ontem", null, gestor), 400);

        novaPredicao(op);
        var antes = chamar("GET", "/api/dashboard", null, gestor, 200);
        assertNotNull(caches.getCache(Caches.PAINEL));
        long geracao = Caches.geracaoPainel();
        assertNotNull(caches.getCache(Caches.PAINEL).get("null|null|" + geracao), "o painel deveria estar em cache");
        long total = antes.get("totalPredicoes").asLong();
        assertTrue(total >= 1);
        assertTrue(antes.get("totalRegistrosAnalisados").asLong() >= 1);
        assertEquals(3, antes.get("predicoesPorFaixa").size());
        long soma = 0; double pct = 0;
        for (var f : antes.get("predicoesPorFaixa")) { soma += f.get("total").asLong(); pct += f.get("percentual").asDouble(); }
        assertEquals(total, soma);
        assertEquals(100.0, pct, 0.1);
        long porUsuario = 0;
        for (var u : antes.get("analisesPorUsuario")) porUsuario += u.get("total").asLong();
        assertEquals(total, porUsuario);
        long porDia = 0;
        for (var d : antes.get("evolucaoPorDia")) porDia += d.get("total").asLong();
        assertEquals(total, porDia);
        assertFalse(antes.toString().contains("senha"));

        long revisoesAntes = antes.get("pedidosRevisao").asLong();
        long p = novaPredicao(op);
        assertTrue(Caches.geracaoPainel() > geracao, "nova predição deve mudar a geração do painel");
        assertNull(caches.getCache(Caches.PAINEL).get("null|null|" + geracao), "nova predição deve esvaziar o cache");
        assertEquals(total + 1, chamar("GET", "/api/dashboard", null, gestor, 200).get("totalPredicoes").asLong());
        chamar("PUT", "/api/predicoes/" + p + "/revisao", null, op, 204);
        assertEquals(revisoesAntes + 1, chamar("GET", "/api/dashboard", null, gestor, 200).get("pedidosRevisao").asLong());

        String hoje = LocalDate.now(Paginacao.ZONA).toString();
        var hojeJson = chamar("GET", "/api/dashboard?inicio=" + hoje + "&fim=" + hoje, null, gestor, 200);
        assertEquals(1, hojeJson.get("evolucaoPorDia").size());
        assertEquals(hoje, hojeJson.get("evolucaoPorDia").get(0).get("data").asString());
        var vazio = chamar("GET", "/api/dashboard?inicio=2020-01-01&fim=2020-01-03", null, gestor, 200);
        assertEquals(0, vazio.get("totalPredicoes").asLong());
        assertEquals(3, vazio.get("evolucaoPorDia").size());
        assertEquals(0.0, vazio.get("predicoesPorFaixa").get(0).get("percentual").asDouble());
    }

    // Exportação

    @Test void exportacaoCsvTemBomCabecalhoFiltrosAuditoriaENeutralizaFormulas() throws Exception {
        String gestor = gestor();
        criarUsuario(gestor, "+cmd@teste.local", "OPERADOR");
        novaPredicao(entrar("+cmd@teste.local", SENHA_NOVA));

        var r = enviar("GET", "/api/auditoria/export.csv", null, gestor);
        assertEquals(200, r.statusCode(), r.body());
        assertTrue(r.headers().firstValue("Content-Type").orElse("").startsWith("text/csv"));
        assertTrue(r.headers().firstValue("Content-Type").orElse("").toLowerCase().contains("utf-8"));
        assertTrue(r.headers().firstValue("Content-Disposition").orElse("").startsWith("attachment"));
        assertTrue(r.body().startsWith("﻿Id da predição;Id do caso;Usuário;Data e hora;Faixa de risco;Probabilidade;Versão do modelo;Revisão solicitada"));
        assertTrue(r.body().contains("'+cmd@teste.local"), r.body());
        assertFalse(r.body().contains(";+cmd@teste.local"));
        assertFalse(r.body().contains("DISPNEIA"), "a ficha clínica não deve ser exportada");

        var filtrada = enviar("GET", "/api/auditoria/export.csv?email=%2Bcmd@teste.local&inicio=2020-01-01", null, gestor);
        assertEquals(200, filtrada.statusCode());
        var linhas = filtrada.body().split("\r\n");
        assertTrue(linhas.length >= 2);
        for (int i = 1; i < linhas.length; i++) assertTrue(linhas[i].contains("'+cmd@teste.local"), linhas[i]);
        var vazia = enviar("GET", "/api/auditoria/export.csv?fim=2020-01-01", null, gestor);
        assertEquals(1, vazia.body().split("\r\n").length);

        var trilha = chamar("GET", "/api/auditoria/operacoes?acao=AUDITORIA_EXPORTAR", null, gestor, 200);
        assertTrue(trilha.size() >= 1);
        assertTrue(trilha.get(0).get("detalhe").asString().startsWith("linhas="));

        problema(enviar("GET", "/api/auditoria/export.csv", null, null), 401);
        problema(enviar("GET", "/api/auditoria/export.csv", null, operador()), 403);
        problema(enviar("GET", "/api/auditoria/export.csv?faixa=Enorme", null, gestor), 400);
        problema(enviar("GET", "/api/auditoria/export.csv?inicio=2026-12-01&fim=2026-11-01", null, gestor), 400);
    }

    // Gestão de usuários

    @Test void gestaoDeUsuariosCriaListaConsultaESoOGestorAcessa() throws Exception {
        String gestor = gestor(), op = operador();
        long id = criarUsuario(gestor, "Novo.Operador@Teste.Local", "OPERADOR");
        var u = chamar("GET", "/api/usuarios/" + id, null, gestor, 200);
        assertEquals("novo.operador@teste.local", u.get("email").asString());
        assertEquals("OPERADOR", u.get("perfil").asString());
        assertTrue(u.get("ativo").asBoolean());
        assertFalse(u.has("senha"));
        var lista = enviar("GET", "/api/usuarios", null, gestor);
        assertEquals(200, lista.statusCode());
        assertFalse(lista.body().contains("senha"));
        assertFalse(lista.body().contains("$2a$"));
        assertNotNull(entrar("novo.operador@teste.local", SENHA_NOVA));
        assertEquals("OPERADOR", chamar("GET", "/api/usuarios/" + id, null, gestor, 200).get("perfil").asString());
        var hash = banco.sql("SELECT senha FROM usuarios WHERE id=?").param(id).query(String.class).single();
        assertTrue(hash.startsWith("$2"), "a senha deve estar em BCrypt");

        problema(enviar("POST", "/api/usuarios", "{\"email\":\"novo.operador@teste.local\",\"senha\":\"" + SENHA_NOVA + "\",\"perfil\":\"OPERADOR\"}", gestor), 409);
        problema(enviar("GET", "/api/usuarios/999999", null, gestor), 404);
        problema(enviar("GET", "/api/usuarios/abc", null, gestor), 400);
        for (var chamada : new String[][]{{"GET", "/api/usuarios"}, {"GET", "/api/usuarios/" + id}, {"PUT", "/api/usuarios/" + id + "/desativar"},
                {"PUT", "/api/usuarios/" + id + "/ativar"}, {"PUT", "/api/usuarios/" + id + "/perfil"}, {"POST", "/api/usuarios"}}) {
            problema(enviar(chamada[0], chamada[1], chamada[0].equals("GET") ? null : "{}", op), 403);
            problema(enviar(chamada[0], chamada[1], chamada[0].equals("GET") ? null : "{}", null), 401);
        }
        var trilha = chamar("GET", "/api/auditoria/operacoes?acao=USUARIO_CRIAR", null, gestor, 200);
        assertTrue(trilha.size() >= 1);
        assertFalse(trilha.toString().contains(SENHA_NOVA));
    }

    @Test void criacaoDeUsuarioValidaEmailSenhaEPerfil() throws Exception {
        String gestor = gestor();
        String base = "\"email\":\"valida@teste.local\",\"senha\":\"" + SENHA_NOVA + "\",\"perfil\":\"OPERADOR\"";
        var curta = enviar("POST", "/api/usuarios", "{\"email\":\"a@teste.local\",\"senha\":\"curta-demai\",\"perfil\":\"OPERADOR\"}", gestor);
        problema(curta, 400);
        assertEquals("senha", json.readTree(curta.body()).get("erros").get(0).get("campo").asString());
        assertFalse(curta.body().contains("curta-demai"), "a resposta não pode repetir a senha");
        problema(enviar("POST", "/api/usuarios", "{\"email\":\"b@teste.local\",\"senha\":\"" + "a".repeat(73) + "\",\"perfil\":\"OPERADOR\"}", gestor), 400);
        problema(enviar("POST", "/api/usuarios", "{\"email\":\"c@teste.local\",\"senha\":\"" + "é".repeat(40) + "\",\"perfil\":\"OPERADOR\"}", gestor), 400);
        problema(enviar("POST", "/api/usuarios", "{\"email\":\"nao-e-email\",\"senha\":\"" + SENHA_NOVA + "\",\"perfil\":\"OPERADOR\"}", gestor), 400);
        problema(enviar("POST", "/api/usuarios", "{\"email\":\"d@teste.local\",\"senha\":\"" + SENHA_NOVA + "\",\"perfil\":\"ADMIN\"}", gestor), 400);
        problema(enviar("POST", "/api/usuarios", "{\"email\":\"e@teste.local\",\"senha\":\"" + SENHA_NOVA + "\"}", gestor), 400);
        problema(enviar("POST", "/api/usuarios", "{" + base + ",\"extra\":1}", gestor), 400);
        problema(enviar("POST", "/api/usuarios", "{nao e json", gestor), 400);
        chamar("POST", "/api/usuarios", "{" + base + "}", gestor, 201);
        // 72 bytes exatos são aceitos
        chamar("POST", "/api/usuarios", "{\"email\":\"f@teste.local\",\"senha\":\"" + "a".repeat(72) + "\",\"perfil\":\"OPERADOR\"}", gestor, 201);
    }

    @Test void desativarBloqueiaLoginETokenEAtivarRestaura() throws Exception {
        String gestor = gestor();
        long id = criarUsuario(gestor, "temporario@teste.local", "OPERADOR");
        String token = entrar("temporario@teste.local", SENHA_NOVA);
        chamar("GET", "/api/casos", null, token, 200);
        String refresh = chamar("POST", "/api/login", "{\"email\":\"temporario@teste.local\",\"senha\":\"" + SENHA_NOVA + "\"}",
            null, 200).get("refreshToken").asString();

        assertFalse(chamar("PUT", "/api/usuarios/" + id + "/desativar", null, gestor, 200).get("ativo").asBoolean());
        assertFalse(chamar("PUT", "/api/usuarios/" + id + "/desativar", null, gestor, 200).get("ativo").asBoolean());
        problema(enviar("GET", "/api/casos", null, token), 401);
        problema(enviar("POST", "/api/login", "{\"email\":\"temporario@teste.local\",\"senha\":\"" + SENHA_NOVA + "\"}", null), 401);

        assertTrue(chamar("PUT", "/api/usuarios/" + id + "/ativar", null, gestor, 200).get("ativo").asBoolean());
        chamar("GET", "/api/casos", null, token, 200);
        // a desativação revogou os refresh tokens na hora: reativar não ressuscita a sessão antiga
        problema(enviar("POST", "/api/refresh", "{\"refreshToken\":\"" + refresh + "\"}", null), 401);
        assertNotNull(entrar("temporario@teste.local", SENHA_NOVA));

        problema(enviar("PUT", "/api/usuarios/999999/desativar", null, gestor), 404);
        problema(enviar("PUT", "/api/usuarios/999999/ativar", null, gestor), 404);
        var acoes = chamar("GET", "/api/auditoria/operacoes?entidade=USUARIO&size=200", null, gestor, 200).toString();
        assertTrue(acoes.contains("USUARIO_DESATIVAR") && acoes.contains("USUARIO_ATIVAR"));
        var falhas = chamar("GET", "/api/auditoria/operacoes?acao=LOGIN_FALHA&size=200", null, gestor, 200).toString();
        assertTrue(falhas.contains("usuário desativado"));
    }

    @Test void trocaDePerfilValeNaHoraEProtegeOUltimoGestor() throws Exception {
        String gestor = gestor();
        long eu = idDe(gestor, "gestor@teste.local");
        // Único gestor ativo: nem se desativa nem perde o perfil.
        problema(enviar("PUT", "/api/usuarios/" + eu + "/desativar", null, gestor), 409);
        var rebaixar = enviar("PUT", "/api/usuarios/" + eu + "/perfil", "{\"perfil\":\"OPERADOR\"}", gestor);
        problema(rebaixar, 409);
        assertTrue(rebaixar.body().contains("último gestor"));

        long id = criarUsuario(gestor, "promovido@teste.local", "OPERADOR");
        String antigo = entrar("promovido@teste.local", SENHA_NOVA);
        problema(enviar("GET", "/api/usuarios", null, antigo), 403);
        problema(enviar("PUT", "/api/usuarios/" + id + "/perfil", "{\"perfil\":\"SUPER\"}", gestor), 400);
        assertEquals("GESTOR", chamar("PUT", "/api/usuarios/" + id + "/perfil", "{\"perfil\":\"GESTOR\"}", gestor, 200).get("perfil").asString());
        problema(enviar("GET", "/api/usuarios", null, antigo), 401);
        String novo = entrar("promovido@teste.local", SENHA_NOVA);
        chamar("GET", "/api/usuarios", null, novo, 200);
        // Com dois gestores ativos, rebaixar um deles é permitido.
        assertEquals("OPERADOR", chamar("PUT", "/api/usuarios/" + id + "/perfil", "{\"perfil\":\"OPERADOR\"}", gestor, 200).get("perfil").asString());
        problema(enviar("GET", "/api/usuarios", null, novo), 401);
    }

    // Cache

    @Test void modeloFicaEmCacheEIgualAoOriginal() throws Exception {
        String op = operador();
        var primeira = enviar("GET", "/api/modelo", null, op);
        assertNotNull(caches.getCache(Caches.MODELO).get(org.springframework.cache.interceptor.SimpleKey.EMPTY));
        var segunda = enviar("GET", "/api/modelo", null, op);
        assertEquals(primeira.body(), segunda.body());
        assertTrue(ok(primeira, 200).has("versao"));
        // dados individuais nunca entram em cache
        for (var nome : caches.getCacheNames()) assertTrue(nome.equals(Caches.MODELO) || nome.equals(Caches.PAINEL), nome);
    }

    @Test void openApiDescreveOsNovosEndpoints() throws Exception {
        var doc = json.readTree(enviar("GET", "/v3/api-docs", null, null).body());
        var caminhos = doc.get("paths");
        for (var c : new String[]{"/api/dashboard", "/api/usuarios", "/api/usuarios/{id}", "/api/usuarios/{id}/perfil",
                "/api/usuarios/{id}/ativar", "/api/usuarios/{id}/desativar", "/api/auditoria/operacoes", "/api/auditoria/export.csv"})
            assertNotNull(caminhos.get(c), c);
        var casos = caminhos.get("/api/casos").get("get");
        assertNotNull(casos.get("responses").get("200").get("headers").get("X-Total-Count"));
        assertNotNull(caminhos.get("/api/usuarios").get("post").get("responses").get("409"));
        assertNotNull(caminhos.get("/api/auditoria/export.csv").get("get").get("responses").get("200").get("content").get("text/csv"));
    }
}
