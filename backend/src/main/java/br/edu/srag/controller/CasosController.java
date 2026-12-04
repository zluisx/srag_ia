package br.edu.srag.controller;

import br.edu.srag.config.Docs;
import br.edu.srag.repository.CasoRepository;
import br.edu.srag.service.AnaliseService;
import br.edu.srag.service.ConsultaService;
import br.edu.srag.service.ModeloService;
import br.edu.srag.util.Paginacao;

import java.time.LocalDate;
import java.util.List;
import org.springframework.http.ResponseEntity;
import io.swagger.v3.oas.annotations.headers.Header;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import tools.jackson.databind.JsonNode;

@RestController
@RequestMapping("/api")
@SecurityRequirement(name="jwt")
public class CasosController {
    private final AnaliseService analises;
    private final ConsultaService consultas;
    public CasosController(AnaliseService analises, ConsultaService consultas) { this.analises=analises; this.consultas=consultas; }
    private long autor(Jwt jwt) { return Long.parseLong(jwt.getSubject()); }

    private static final String JSON = "application/json";
    private static final String P_PAGE = "Número da página, começando em 0. Se page ou size forem enviados, a resposta é a página e os totais vão nos cabeçalhos X-Total-Count, X-Page e X-Size.";
    private static final String P_SIZE = "Itens por página, de 1 a 200 (padrão 20 quando só page é enviado).";
    private static final String P_SORT = "Ordenação no formato campo ou campo,asc|desc. Sem sort, do mais recente ao mais antigo.";
    private static final String ID_CASO = "Identificador do registro (caso), retornado na criação.";

    @GetMapping("/modelo") @Tag(name="Modelo")
    @Operation(summary="Consultar versão, limiares, esquema e métricas",
        description="Devolve os metadados do modelo em uso: versão, limiares de alerta e de risco alto, faixas etárias, ordem dos sinais e métricas de validação. São dados públicos e imutáveis até um novo deploy, por isso ficam em cache de memória.")
    @ApiResponse(responseCode="200", description="Metadados do modelo.",
        content=@Content(mediaType=JSON, examples=@ExampleObject(name="Modelo", value=Docs.MODELO)))
    @Docs.Erro401
    public JsonNode modelo() { return consultas.modelo(); }

    @GetMapping("/casos") @Tag(name="Casos")
    @Operation(summary="Listar os próprios registros ativos",
        description="Lista os registros de admissão do solicitante que não foram arquivados, do mais recente ao mais antigo. Sem page e size devolve um array com no máximo 500 itens. Com page ou size devolve a página, também como array. Ordenação permitida: id.")
    @ApiResponse(responseCode="200", description="Lista de registros ativos, possivelmente vazia.",
        headers={@Header(name="X-Total-Count", description="Total de itens que atendem à consulta (só com paginação)."),
                 @Header(name="X-Page", description="Página devolvida (só com paginação)."),
                 @Header(name="X-Size", description="Tamanho da página (só com paginação).")},
        content=@Content(mediaType=JSON, array=@ArraySchema(schema=@Schema(implementation=CasoRepository.Caso.class)),
            examples=@ExampleObject(name="Lista", value=Docs.CASOS)))
    @Docs.Erro400 @Docs.Erro401 @Docs.Erro429
    public ResponseEntity<List<CasoRepository.Caso>> casos(@AuthenticationPrincipal @Parameter(hidden=true) Jwt jwt,
            @RequestParam(required=false) @Parameter(description=P_PAGE, example="0") Integer page,
            @RequestParam(required=false) @Parameter(description=P_SIZE, example="20") Integer size,
            @RequestParam(required=false) @Parameter(description=P_SORT, example="id,desc") String sort) {
        return analises.casos(autor(jwt),Paginacao.pedido(page,size,sort,CasoRepository.CAMPOS_CASO,"id")).resposta();
    }

    @PostMapping("/casos") @ResponseStatus(HttpStatus.CREATED) @Tag(name="Casos")
    @Operation(summary="Criar registro de admissão",
        description="Cria um registro com a faixa etária e os seis sinais da ficha. Códigos dos sinais: 1 sim, 2 não, 9 ignorado. Ao menos um sinal deve ser conhecido.",
        requestBody=@io.swagger.v3.oas.annotations.parameters.RequestBody(required=true, description="Ficha de admissão.",
            content=@Content(mediaType=JSON, schema=@Schema(implementation=ModeloService.Entrada.class),
                examples=@ExampleObject(name="Ficha", value=Docs.ENTRADA))))
    @ApiResponse(responseCode="201", description="Registro criado.",
        content=@Content(mediaType=JSON, schema=@Schema(implementation=CasoRepository.Caso.class),
            examples=@ExampleObject(name="Caso criado", value=Docs.CASO)))
    @Docs.Erro400 @Docs.Erro401
    public CasoRepository.Caso criar(@AuthenticationPrincipal @Parameter(hidden=true) Jwt jwt,@RequestBody ModeloService.Entrada entrada) {
        return analises.criar(autor(jwt),entrada);
    }

    @GetMapping("/casos/{id}") @Tag(name="Casos")
    @Operation(summary="Consultar um registro ativo do solicitante",
        description="Devolve um registro ativo do próprio solicitante. CasoRepository arquivados ou de outros solicitantes respondem 404.")
    @ApiResponse(responseCode="200", description="Registro encontrado.",
        content=@Content(mediaType=JSON, schema=@Schema(implementation=CasoRepository.Caso.class),
            examples=@ExampleObject(name="Caso", value=Docs.CASO)))
    @Docs.Erro401 @Docs.Erro404
    public CasoRepository.Caso caso(@PathVariable @Parameter(description=ID_CASO, example="12") long id,
            @AuthenticationPrincipal @Parameter(hidden=true) Jwt jwt) { return analises.caso(id,autor(jwt)); }

    @PutMapping("/casos/{id}") @Tag(name="Casos")
    @Operation(summary="Atualizar os atributos da admissão",
        description="Substitui a ficha do registro. Predições anteriores mantêm o instantâneo da entrada original. Registro arquivado responde 409.",
        requestBody=@io.swagger.v3.oas.annotations.parameters.RequestBody(required=true, description="Nova ficha de admissão.",
            content=@Content(mediaType=JSON, schema=@Schema(implementation=ModeloService.Entrada.class),
                examples=@ExampleObject(name="Ficha", value=Docs.ENTRADA))))
    @ApiResponse(responseCode="200", description="Registro atualizado.",
        content=@Content(mediaType=JSON, schema=@Schema(implementation=CasoRepository.Caso.class),
            examples=@ExampleObject(name="Caso atualizado", value=Docs.CASO)))
    @Docs.Erro400 @Docs.Erro401 @Docs.Erro404 @Docs.Erro409
    public CasoRepository.Caso editar(@PathVariable @Parameter(description=ID_CASO, example="12") long id,
            @AuthenticationPrincipal @Parameter(hidden=true) Jwt jwt,@RequestBody ModeloService.Entrada entrada) {
        return analises.editar(id,autor(jwt),entrada);
    }

    @DeleteMapping("/casos/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) @Tag(name="Casos")
    @Operation(summary="Arquivar registro e preservar histórico",
        description="Exclusão lógica: o registro deixa de aparecer nas consultas, mas as predições continuam no histórico. Arquivar de novo responde 409.")
    @ApiResponse(responseCode="204", description="Registro arquivado, sem corpo.")
    @Docs.Erro401 @Docs.Erro404 @Docs.Erro409
    public void excluir(@PathVariable @Parameter(description=ID_CASO, example="12") long id,
            @AuthenticationPrincipal @Parameter(hidden=true) Jwt jwt) { analises.arquivar(id,autor(jwt)); }

    @PostMapping("/casos/{id}/predicoes") @ResponseStatus(HttpStatus.CREATED) @Tag(name="Predições")
    @Operation(summary="Executar modelo e gravar nova predição",
        description="Roda o modelo sobre a ficha atual do registro e grava uma nova predição, sem apagar as anteriores. Registro arquivado responde 409.")
    @ApiResponse(responseCode="201", description="Predição gravada, com probabilidade, faixa, versão do modelo e até três fatores.",
        content=@Content(mediaType=JSON, schema=@Schema(implementation=CasoRepository.Predicao.class),
            examples=@ExampleObject(name="Predição", value=Docs.PREDICAO)))
    @Docs.Erro401 @Docs.Erro404 @Docs.Erro409
    public CasoRepository.Predicao prever(@PathVariable @Parameter(description=ID_CASO, example="12") long id,
            @AuthenticationPrincipal @Parameter(hidden=true) Jwt jwt) { return analises.executar(id,autor(jwt)); }

    @GetMapping("/predicoes") @Tag(name="Predições")
    @Operation(summary="Consultar histórico próprio, com filtros e paginação opcional",
        description="Lista as predições do próprio solicitante, da mais recente à mais antiga. Cada usuário só vê as suas, mesmo que informe o e-mail de outra pessoa (o resultado vem vazio). Sem page e size devolve um array com no máximo 500 itens. Ordenação permitida: id, instante, faixa, caso.")
    @ApiResponse(responseCode="200", description="Histórico de predições, possivelmente vazio.",
        headers={@Header(name="X-Total-Count", description="Total de itens que atendem à consulta (só com paginação)."),
                 @Header(name="X-Page", description="Página devolvida (só com paginação)."),
                 @Header(name="X-Size", description="Tamanho da página (só com paginação).")},
        content=@Content(mediaType=JSON, array=@ArraySchema(schema=@Schema(implementation=CasoRepository.Predicao.class)),
            examples=@ExampleObject(name="Histórico", value=Docs.PREDICOES)))
    @Docs.Erro400 @Docs.Erro401 @Docs.Erro429
    public ResponseEntity<List<CasoRepository.Predicao>> historico(
            @RequestParam(required=false) @Parameter(description="Filtra o histórico por um caso.", example="12") Long caso,
            @RequestParam(required=false) @Parameter(description="E-mail do autor. Só tem efeito para o próprio e-mail.", example="operador@demo.local") String email,
            @RequestParam(required=false) @Parameter(description="Faixa de risco.", schema=@Schema(allowableValues={"Baixo","Médio","Alto"}), example="Alto") String faixa,
            @RequestParam(required=false) @Parameter(description="Data inicial inclusiva, no formato AAAA-MM-DD.", example="2026-11-01") LocalDate inicio,
            @RequestParam(required=false) @Parameter(description="Data final inclusiva, no formato AAAA-MM-DD.", example="2026-11-30") LocalDate fim,
            @RequestParam(required=false) @Parameter(description=P_PAGE, example="0") Integer page,
            @RequestParam(required=false) @Parameter(description=P_SIZE, example="20") Integer size,
            @RequestParam(required=false) @Parameter(description=P_SORT, example="instante,desc") String sort,
            @AuthenticationPrincipal @Parameter(hidden=true) Jwt jwt) {
        var filtro = new CasoRepository.Filtro(autor(jwt),caso,email,faixa,inicio,fim);
        return analises.historico(filtro,Paginacao.pedido(page,size,sort,CasoRepository.CAMPOS_PREDICAO,"id")).resposta();
    }

    @PutMapping("/predicoes/{id}/revisao") @ResponseStatus(HttpStatus.NO_CONTENT) @Tag(name="Predições")
    @Operation(summary="Solicitar revisão humana",
        description="Marca a predição para revisão humana. O gestor vê o pedido na auditoria.")
    @ApiResponse(responseCode="204", description="Revisão solicitada, sem corpo.")
    @Docs.Erro401 @Docs.Erro404
    public void revisao(@PathVariable @Parameter(description="Identificador da predição.", example="31") long id,
            @AuthenticationPrincipal @Parameter(hidden=true) Jwt jwt) { analises.revisar(id,autor(jwt)); }

    @GetMapping("/auditoria") @Tag(name="Auditoria")
    @Operation(summary="Consultar histórico geral e pedidos de revisão como gestor",
        description="Exclusivo do perfil GESTOR. Lista predições de todos os usuários com filtros opcionais. Sem page e size devolve um array com no máximo 500 itens. Com page ou size devolve a página, também como array. Ordenação permitida: id, instante, faixa, caso.")
    @ApiResponse(responseCode="200", description="Predições que atendem aos filtros, possivelmente vazio.",
        headers={@Header(name="X-Total-Count", description="Total de itens que atendem à consulta (só com paginação)."),
                 @Header(name="X-Page", description="Página devolvida (só com paginação)."),
                 @Header(name="X-Size", description="Tamanho da página (só com paginação).")},
        content=@Content(mediaType=JSON, array=@ArraySchema(schema=@Schema(implementation=CasoRepository.Predicao.class)),
            examples=@ExampleObject(name="Auditoria", value=Docs.PREDICOES)))
    @Docs.Erro400 @Docs.Erro401 @Docs.Erro403 @Docs.Erro429
    public ResponseEntity<List<CasoRepository.Predicao>> auditoria(
            @RequestParam(required=false) @Parameter(description="E-mail do usuário autor das predições.", example="operador@demo.local") String email,
            @RequestParam(required=false) @Parameter(description="Faixa de risco.", schema=@Schema(allowableValues={"Baixo","Médio","Alto"}), example="Alto") String faixa,
            @RequestParam(required=false) @Parameter(description="Data inicial inclusiva, no formato AAAA-MM-DD.", example="2026-11-01") LocalDate inicio,
            @RequestParam(required=false) @Parameter(description="Data final inclusiva, no formato AAAA-MM-DD.", example="2026-11-30") LocalDate fim,
            @RequestParam(required=false) @Parameter(description=P_PAGE, example="0") Integer page,
            @RequestParam(required=false) @Parameter(description=P_SIZE, example="20") Integer size,
            @RequestParam(required=false) @Parameter(description=P_SORT, example="instante,desc") String sort) {
        var filtro = new CasoRepository.Filtro(null,null,email,faixa,inicio,fim);
        return analises.historico(filtro,Paginacao.pedido(page,size,sort,CasoRepository.CAMPOS_PREDICAO,"id")).resposta();
    }
}
