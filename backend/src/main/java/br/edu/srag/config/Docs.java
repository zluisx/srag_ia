package br.edu.srag.config;

import br.edu.srag.repository.CasoRepository;

import java.lang.annotation.*;
import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Contact;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.ProblemDetail;

/**
 * Documentação OpenAPI. Reúne a definição geral da API, as tags por recurso, os exemplos em JSON
 * e anotações compostas para as respostas de erro, que seguem o RFC 7807 (application/problem+json).
 * Os valores numéricos dos exemplos são ilustrativos e não vêm de uma execução do modelo.
 */
@Configuration(proxyBeanMethods=false)
@OpenAPIDefinition(
    info=@Info(title="API de Apoio à Regulação de Leitos de UTI em casos de SRAG",
        version="1.0.0",
        description="""
            API REST do Trabalho Final Integrado (contexto 2, SRAG, variante A). Apoia a regulação de leitos de UTI
            no Nordeste com um modelo de regressão logística treinado em dados públicos do SRAG (SIVEP-Gripe).
            O resultado é um apoio à decisão, nunca um diagnóstico, e a decisão final é sempre humana.

            **Autenticação:** faça POST em /api/login, copie o token e use o botão Authorize. O token de acesso vale 30 minutos. O login também devolve um refreshToken de uso único, trocado por um novo par em POST /api/refresh sem pedir a senha de novo. POST /api/logout revoga o refresh token.

            **Perfis:** OPERADOR gerencia os próprios registros e predições. GESTOR consulta a auditoria, exporta CSV, vê o painel e gerencia usuários.

            **Paginação:** GET /api/casos, /api/predicoes, /api/auditoria e /api/auditoria/operacoes aceitam page, size (máximo 200) e sort. Sem eles, devolvem um array com no máximo 500 itens. Com eles, o corpo continua sendo um array e os totais vão nos cabeçalhos X-Total-Count, X-Page e X-Size.

            **Limite de uso:** /api/** tem limite de requisições por IP e por usuário. Ao exceder, a resposta é 429 com o cabeçalho Retry-After.

            **Erros:** todas as falhas voltam como application/problem+json (RFC 7807), com título e detalhe em português.
            """,
        contact=@Contact(name="Equipe do projeto SRAG, UNIFSA")),
    tags={
        @Tag(name="Sessão", description="Autenticação por e-mail e senha, renovação por refresh token com rotação e encerramento de sessão."),
        @Tag(name="Modelo", description="Metadados públicos do modelo: versão, limiares, esquema e métricas."),
        @Tag(name="Casos", description="CasoRepository de admissão do solicitante, com exclusão lógica (arquivamento)."),
        @Tag(name="Predições", description="Execuções do modelo sobre um caso. Cada execução gera um novo registro no histórico."),
        @Tag(name="Auditoria", description="Consulta geral de predições, trilha de auditoria das operações e exportação CSV. Exclusiva do perfil GESTOR."),
        @Tag(name="Painel", description="Indicadores gerenciais agregados. Exclusivo do perfil GESTOR."),
        @Tag(name="Usuários", description="Gestão de contas. Exclusiva do perfil GESTOR.")})
public class Docs {
    public static final String PROBLEMA = "application/problem+json";

    public static final String ENTRADA = """
        {"idade":4,"sinais":{"DISPNEIA":"1","DESC_RESP":"1","SATURACAO":"2","FEBRE":"1","TOSSE":"1","FADIGA":"9"}}""";
    public static final String CASO = """
        {"id":12,"entrada":{"idade":4,"sinais":{"DISPNEIA":"1","DESC_RESP":"1","SATURACAO":"2","FEBRE":"1","TOSSE":"1","FADIGA":"9"}}}""";
    public static final String CASOS = "[" + CASO + "]";
    public static final String PREDICAO = """
        {"id":31,"caso":12,"usuario":"operador@demo.local","instante":"2026-11-27T10:15:30-03:00",
         "entrada":{"idade":4,"sinais":{"DISPNEIA":"1","DESC_RESP":"1","SATURACAO":"2","FEBRE":"1","TOSSE":"1","FADIGA":"9"}},
         "resultado":{"probabilidade":0.1234,"alerta":true,"faixa":"Alto","versao":"uti-exemplo",
           "fatores":[{"campo":"DISPNEIA","referencia":"1","diferenca":0.0412},{"campo":"idade","referencia":"0","diferenca":-0.0187}]},
         "revisao":false}""";
    public static final String PREDICOES = "[" + PREDICAO + "]";
    public static final String LOGIN_REQ = """
        {"email":"operador@demo.local","senha":"senha-com-12-ou-mais-caracteres"}""";
    public static final String LOGIN_RES = """
        {"token":"eyJhbGciOiJIUzI1NiJ9.eyJpc3MiOiJyZWd1bGFjYW8tc3JhZyJ9.assinatura","perfil":"OPERADOR","email":"operador@demo.local","refreshToken":"q3Zk0m1x9Tn5oR7yB2cH8uLw4dEaGfJp6VsXiNtYb-A","expiraEm":1800}""";
    public static final String REFRESH_REQ = """
        {"refreshToken":"q3Zk0m1x9Tn5oR7yB2cH8uLw4dEaGfJp6VsXiNtYb-A"}""";
    public static final String REFRESH_RES = """
        {"token":"eyJhbGciOiJIUzI1NiJ9.eyJpc3MiOiJyZWd1bGFjYW8tc3JhZyJ9.novaassinatura","perfil":"OPERADOR","email":"operador@demo.local","refreshToken":"Zp8Lr2Wq5Hn1Ku7Ej3Cx9Vt0BsAyMdGfO4iNbTa6RcY","expiraEm":1800}""";
    public static final String MODELO = """
        {"versao":"uti-exemplo","modelo":"Regressão logística","limiar":0.0527,"alto":0.0918,
         "idades":["Menos de 1 ano","1 a 4 anos","5 a 17 anos","18 a 39 anos","40 a 59 anos","60 a 79 anos","80 anos ou mais"],
         "ordem":["DISPNEIA","DESC_RESP","SATURACAO","FEBRE","TOSSE","FADIGA"]}""";

    public static final String OPERACOES = """
        [{"id":57,"acao":"CASO_CRIAR","entidade":"CASO","entidadeId":12,"usuario":"operador@demo.local",
          "instante":"2026-11-27T10:15:30-03:00","detalhe":null},
         {"id":58,"acao":"PREDICAO_CRIAR","entidade":"PREDICAO","entidadeId":31,"usuario":"operador@demo.local",
          "instante":"2026-11-27T10:15:41-03:00","detalhe":"caso=12; faixa=Alto; versao=uti-exemplo"}]""";
    public static final String PAINEL = """
        {"periodo":{"inicio":"2026-11-26","fim":"2026-11-27"},"totalRegistrosAnalisados":5,"totalPredicoes":8,"pedidosRevisao":1,
         "predicoesPorFaixa":[{"faixa":"Baixo","total":4,"percentual":50.0},{"faixa":"Médio","total":2,"percentual":25.0},
                              {"faixa":"Alto","total":2,"percentual":25.0}],
         "analisesPorUsuario":[{"usuario":"operador@demo.local","total":8}],
         "evolucaoPorDia":[{"data":"2026-11-26","total":3},{"data":"2026-11-27","total":5}]}""";
    public static final String USUARIO = """
        {"id":2,"email":"novo.operador@demo.local","perfil":"OPERADOR","ativo":true}""";
    public static final String USUARIOS = "[" + USUARIO + "]";
    public static final String USUARIO_REQ = """
        {"email":"novo.operador@demo.local","senha":"senha-com-12-ou-mais-caracteres","perfil":"OPERADOR"}""";
    public static final String PERFIL_REQ = """
        {"perfil":"GESTOR"}""";
    public static final String CSV = "Id da predição;Id do caso;Usuário;Data e hora;Faixa de risco;Probabilidade;Versão do modelo;Revisão solicitada\r\n"
        + "31;12;operador@demo.local;2026-11-27 10:15:30;Alto;0,1234;uti-exemplo;Não";

    public static final String E400 = """
        {"type":"about:blank","title":"Requisição inválida","status":400,
         "detail":"Dados inválidos. email: Informe um e-mail válido.","instance":"/api/login",
         "erros":[{"campo":"email","motivo":"Informe um e-mail válido."}]}""";
    public static final String E401 = """
        {"type":"about:blank","title":"Autenticação necessária","status":401,
         "detail":"Autenticação necessária ou sessão expirada.","instance":"/api/casos"}""";
    public static final String E403 = """
        {"type":"about:blank","title":"Acesso negado","status":403,
         "detail":"O perfil não tem acesso a este recurso.","instance":"/api/auditoria"}""";
    public static final String E404 = """
        {"type":"about:blank","title":"Recurso não encontrado","status":404,
         "detail":"Registro não encontrado.","instance":"/api/casos/999"}""";
    public static final String E409 = """
        {"type":"about:blank","title":"Conflito de estado","status":409,
         "detail":"O registro já está arquivado e não pode ser editado.","instance":"/api/casos/12"}""";
    public static final String E429 = """
        {"type":"about:blank","title":"Muitas tentativas","status":429,
         "detail":"Muitas tentativas. Aguarde alguns minutos.","instance":"/api/login"}""";

    // Respostas de erro reutilizáveis: anotações compostas, lidas pelo springdoc como @ApiResponse.

    @Retention(RetentionPolicy.RUNTIME) @Target({ElementType.METHOD, ElementType.TYPE})
    @ApiResponse(responseCode="400", description="Dados inválidos. O corpo traz o detalhe e, na validação, a lista de campos e motivos.",
        content=@Content(mediaType=PROBLEMA, schema=@Schema(implementation=ProblemDetail.class),
            examples=@ExampleObject(name="Validação", value=E400)))
    public @interface Erro400 {}

    @Retention(RetentionPolicy.RUNTIME) @Target({ElementType.METHOD, ElementType.TYPE})
    @ApiResponse(responseCode="401", description="Token ausente, inválido ou expirado (ou, no login, e-mail ou senha incorretos).",
        content=@Content(mediaType=PROBLEMA, schema=@Schema(implementation=ProblemDetail.class),
            examples=@ExampleObject(name="Sem sessão", value=E401)))
    public @interface Erro401 {}

    @Retention(RetentionPolicy.RUNTIME) @Target({ElementType.METHOD, ElementType.TYPE})
    @ApiResponse(responseCode="403", description="O perfil autenticado não tem acesso ao recurso.",
        content=@Content(mediaType=PROBLEMA, schema=@Schema(implementation=ProblemDetail.class),
            examples=@ExampleObject(name="Perfil insuficiente", value=E403)))
    public @interface Erro403 {}

    @Retention(RetentionPolicy.RUNTIME) @Target({ElementType.METHOD, ElementType.TYPE})
    @ApiResponse(responseCode="404", description="Registro inexistente, excluído ou de outro solicitante.",
        content=@Content(mediaType=PROBLEMA, schema=@Schema(implementation=ProblemDetail.class),
            examples=@ExampleObject(name="Não encontrado", value=E404)))
    public @interface Erro404 {}

    @Retention(RetentionPolicy.RUNTIME) @Target({ElementType.METHOD, ElementType.TYPE})
    @ApiResponse(responseCode="409", description="A operação conflita com o estado atual: registro arquivado, e-mail já cadastrado ou regra de gestão de usuários (desativar a si mesmo, remover o último gestor ativo).",
        content=@Content(mediaType=PROBLEMA, schema=@Schema(implementation=ProblemDetail.class),
            examples=@ExampleObject(name="Registro arquivado", value=E409)))
    public @interface Erro409 {}

    @Retention(RetentionPolicy.RUNTIME) @Target({ElementType.METHOD, ElementType.TYPE})
    @ApiResponse(responseCode="429", description="Limite de tentativas de login ou de requisições excedido. Com o limite geral, o cabeçalho Retry-After informa os segundos de espera.",
        content=@Content(mediaType=PROBLEMA, schema=@Schema(implementation=ProblemDetail.class),
            examples=@ExampleObject(name="Bloqueio temporário", value=E429)))
    public @interface Erro429 {}
}
