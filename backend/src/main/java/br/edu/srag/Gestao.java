package br.edu.srag;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

/**
 * Rotas exclusivas do perfil GESTOR (a regra está em {@link Seguranca}): trilha de auditoria das
 * operações, exportação CSV e painel gerencial.
 */
@RestController
@RequestMapping("/api")
@SecurityRequirement(name="jwt")
class Gestao {
    private static final String JSON = "application/json";
    private static final String CSV = "text/csv";
    private final Operacoes operacoes;
    private final Registros registros;
    private final Consultas consultas;
    Gestao(Operacoes operacoes, Registros registros, Consultas consultas) {
        this.operacoes = operacoes; this.registros = registros; this.consultas = consultas;
    }
    private static long autor(Jwt jwt) { return Long.parseLong(jwt.getSubject()); }

    @GetMapping("/auditoria/operacoes") @Tag(name="Auditoria")
    @Operation(summary="Consultar a trilha de auditoria das operações",
        description="Exclusivo do perfil GESTOR. Lista as operações registradas (criar, editar e arquivar caso, nova predição, pedido de revisão, gestão de usuários, login e exportação). A trilha é somente de leitura e nunca guarda senha, token nem dados clínicos. Sem page e size devolve um array com no máximo 500 itens. Ordenação permitida: id, instante, acao, entidade.")
    @ApiResponse(responseCode="200", description="Operações que atendem aos filtros, possivelmente vazio.",
        headers={@Header(name="X-Total-Count", description="Total de itens que atendem aos filtros (só com paginação)."),
                 @Header(name="X-Page", description="Página devolvida (só com paginação)."),
                 @Header(name="X-Size", description="Tamanho da página (só com paginação).")},
        content=@Content(mediaType=JSON, array=@ArraySchema(schema=@Schema(implementation=Operacoes.Operacao.class)),
            examples=@ExampleObject(name="Operações", value=Docs.OPERACOES)))
    @Docs.Erro400 @Docs.Erro401 @Docs.Erro403 @Docs.Erro429
    ResponseEntity<List<Operacoes.Operacao>> operacoes(
            @RequestParam(required=false) @Parameter(description="Ação registrada.", example="CASO_CRIAR") String acao,
            @RequestParam(required=false) @Parameter(description="Entidade afetada: SESSAO, CASO, PREDICAO, USUARIO ou AUDITORIA.", example="CASO") String entidade,
            @RequestParam(required=false) @Parameter(description="E-mail do usuário que executou a operação.", example="operador@demo.local") String usuario,
            @RequestParam(required=false) @Parameter(description="Data inicial inclusiva, no formato AAAA-MM-DD.", example="2026-11-01") LocalDate inicio,
            @RequestParam(required=false) @Parameter(description="Data final inclusiva, no formato AAAA-MM-DD.", example="2026-11-30") LocalDate fim,
            @RequestParam(required=false) @Parameter(description="Número da página, começando em 0. Se page ou size forem enviados, a resposta é a página e os totais vão nos cabeçalhos X-Total-Count, X-Page e X-Size.", example="0") Integer page,
            @RequestParam(required=false) @Parameter(description="Itens por página, de 1 a 200 (padrão 20 quando só page é enviado).", example="20") Integer size,
            @RequestParam(required=false) @Parameter(description="Ordenação no formato campo ou campo,asc|desc. Sem sort, do mais recente ao mais antigo.", example="instante,desc") String sort) {
        var filtro = new Operacoes.Filtro(acao, entidade, usuario, inicio, fim);
        return operacoes.listar(filtro, Paginacao.pedido(page, size, sort, Operacoes.CAMPOS, "id")).resposta();
    }

    @GetMapping("/auditoria/export.csv") @Tag(name="Auditoria")
    @Operation(summary="Exportar a auditoria de predições em CSV",
        description="Exclusivo do perfil GESTOR. Aceita os mesmos filtros de GET /api/auditoria e exporta até 10.000 linhas, da mais recente à mais antiga. Arquivo UTF-8 com BOM, separador ponto e vírgula e decimal com vírgula, para abrir direto no Excel em português. Só leva colunas necessárias para auditar (sem a ficha clínica). Células de texto que começam com = + - @ recebem uma aspa simples inicial contra injeção de fórmula. A exportação fica registrada na trilha de auditoria.")
    @ApiResponse(responseCode="200", description="Arquivo CSV para download.",
        headers=@Header(name="Content-Disposition", description="attachment; filename=\"auditoria-AAAAMMDD.csv\""),
        content=@Content(mediaType=CSV, schema=@Schema(type="string"), examples=@ExampleObject(name="CSV", value=Docs.CSV)))
    @Docs.Erro400 @Docs.Erro401 @Docs.Erro403 @Docs.Erro429
    ResponseEntity<byte[]> exportar(
            @RequestParam(required=false) @Parameter(description="E-mail do usuário autor das predições.", example="operador@demo.local") String email,
            @RequestParam(required=false) @Parameter(description="Faixa de risco.", schema=@Schema(allowableValues={"Baixo","Médio","Alto"}), example="Alto") String faixa,
            @RequestParam(required=false) @Parameter(description="Data inicial inclusiva, no formato AAAA-MM-DD.", example="2026-11-01") LocalDate inicio,
            @RequestParam(required=false) @Parameter(description="Data final inclusiva, no formato AAAA-MM-DD.", example="2026-11-30") LocalDate fim,
            @AuthenticationPrincipal @Parameter(hidden=true) Jwt jwt) {
        var linhas = registros.exportar(new Registros.Filtro(null, null, email, faixa, inicio, fim));
        var usados = new ArrayList<String>();
        if (email != null) usados.add("usuário");
        if (faixa != null) usados.add("faixa");
        if (inicio != null) usados.add("início");
        if (fim != null) usados.add("fim");
        operacoes.registrar("AUDITORIA_EXPORTAR", "AUDITORIA", null, autor(jwt),
            "linhas=" + linhas.size() + "; filtros=" + (usados.isEmpty() ? "nenhum" : String.join(",", usados)));
        var nome = "auditoria-" + LocalDate.now(Paginacao.ZONA).format(DateTimeFormatter.BASIC_ISO_DATE) + ".csv";
        return ResponseEntity.ok()
            .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
            .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(nome).build().toString())
            .header(HttpHeaders.CACHE_CONTROL, "no-store")
            .body(csv(linhas));
    }

    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /** Monta o CSV: BOM, cabeçalho em português e uma linha por predição, sem a ficha clínica. */
    static byte[] csv(List<Registros.Predicao> linhas) {
        var sb = new StringBuilder("﻿");
        sb.append(String.join(";", "Id da predição", "Id do caso", "Usuário", "Data e hora", "Faixa de risco",
            "Probabilidade", "Versão do modelo", "Revisão solicitada")).append("\r\n");
        for (var p : linhas) {
            sb.append(p.id()).append(';').append(p.caso()).append(';').append(celula(p.usuario())).append(';')
              .append(p.instante().atZoneSameInstant(Paginacao.ZONA).format(HORA)).append(';')
              .append(celula(p.resultado().faixa())).append(';')
              .append(String.format(Locale.forLanguageTag("pt-BR"), "%.4f", p.resultado().probabilidade())).append(';')
              .append(celula(p.resultado().versao())).append(';').append(p.revisao() ? "Sim" : "Não").append("\r\n");
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    /**
     * Célula de texto segura: neutraliza injeção de fórmula (valores que começam com = + - @, tabulação ou
     * retorno de carro ganham uma aspa simples inicial) e, se preciso, coloca entre aspas duplicando as aspas.
     */
    static String celula(String valor) {
        if (valor == null) return "";
        var v = valor;
        if (!v.isEmpty() && "=+-@\t\r".indexOf(v.charAt(0)) >= 0) v = "'" + v;
        if (v.contains(";") || v.contains("\"") || v.contains("\n") || v.contains("\r") || v.contains(","))
            v = "\"" + v.replace("\"", "\"\"") + "\"";
        return v;
    }

    @GetMapping("/dashboard") @Tag(name="Painel")
    @Operation(summary="Painel gerencial com agregados por faixa, usuário e dia",
        description="Exclusivo do perfil GESTOR. Devolve o total de registros analisados (casos distintos com ao menos uma predição), o total de predições, os pedidos de revisão, a contagem e o percentual por faixa de risco, as análises por usuário e a evolução diária (dias sem predição aparecem com zero, em intervalos de até 366 dias). Os períodos usam o fuso de São Paulo. Os agregados vêm de consultas SQL com GROUP BY e ficam em cache de memória até surgir uma nova predição ou pedido de revisão.")
    @ApiResponse(responseCode="200", description="Agregados do período.",
        content=@Content(mediaType=JSON, schema=@Schema(implementation=Consultas.Painel.class),
            examples=@ExampleObject(name="Painel", value=Docs.PAINEL)))
    @Docs.Erro400 @Docs.Erro401 @Docs.Erro403 @Docs.Erro429
    Consultas.Painel dashboard(
            @RequestParam(required=false) @Parameter(description="Data inicial inclusiva, no formato AAAA-MM-DD.", example="2026-11-01") LocalDate inicio,
            @RequestParam(required=false) @Parameter(description="Data final inclusiva, no formato AAAA-MM-DD.", example="2026-11-30") LocalDate fim) {
        return consultas.painel(inicio, fim);
    }
}
