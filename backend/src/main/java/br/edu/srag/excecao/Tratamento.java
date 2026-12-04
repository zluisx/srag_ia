package br.edu.srag.excecao;



import java.util.*;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingPathVariableException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * Tratamento global de erros. Toda resposta de erro segue o RFC 7807 (application/problem+json)
 * com título e detalhe em português. Os pontos de entrada do Spring Security usam o mesmo formato
 * por meio de {@link #problema(HttpStatus, String, String)}.
 */
@RestControllerAdvice
public class Tratamento extends ResponseEntityExceptionHandler {
    private static final Logger LOG = LoggerFactory.getLogger(Tratamento.class);

    public static String titulo(HttpStatusCode status) {
        return switch (status.value()) {
            case 400 -> "Requisição inválida";
            case 401 -> "Autenticação necessária";
            case 403 -> "Acesso negado";
            case 404 -> "Recurso não encontrado";
            case 405 -> "Método não permitido";
            case 406 -> "Formato de resposta não disponível";
            case 409 -> "Conflito de estado";
            case 415 -> "Formato de conteúdo não suportado";
            case 429 -> "Muitas tentativas";
            default -> status.value() >= 500 ? "Erro interno" : "Não foi possível concluir a solicitação";
        };
    }
    public static String detalhePadrao(HttpStatusCode status) {
        return switch (status.value()) {
            case 400 -> "A requisição contém dados inválidos.";
            case 401 -> "Autenticação necessária ou sessão expirada.";
            case 403 -> "O perfil não tem acesso a este recurso.";
            case 404 -> "Recurso não encontrado.";
            case 405 -> "Este método HTTP não é permitido nesta rota.";
            case 406 -> "O servidor não consegue responder no formato solicitado.";
            case 409 -> "A operação conflita com o estado atual do recurso.";
            case 415 -> "Envie o conteúdo como application/json.";
            case 429 -> "Muitas tentativas. Aguarde alguns minutos.";
            default -> status.value() >= 500 ? "Ocorreu um erro inesperado. Tente novamente mais tarde."
                                             : "Não foi possível concluir a solicitação.";
        };
    }
    /** Monta o corpo padrão. Usado também pelos handlers do Spring Security. */
    public static ProblemDetail problema(HttpStatus status, String detalhe, String instancia) {
        var pd = ProblemDetail.forStatusAndDetail(status, detalhe);
        pd.setTitle(titulo(status));
        if (instancia != null) pd.setInstance(java.net.URI.create(instancia.replaceAll("[^A-Za-z0-9/._~-]", "")));
        return pd;
    }
    private static ResponseEntity<Object> resposta(HttpStatus status, String detalhe, HttpHeaders cabecalhos, WebRequest req) {
        return resposta(problema(status, detalhe, caminho(req)), cabecalhos);
    }
    private static ResponseEntity<Object> resposta(ProblemDetail pd, HttpHeaders cabecalhos) {
        var h = new HttpHeaders();
        if (cabecalhos != null) h.putAll(cabecalhos);
        h.setContentType(MediaType.APPLICATION_PROBLEM_JSON);
        return new ResponseEntity<>(pd, h, pd.getStatus());
    }
    private static String caminho(WebRequest req) {
        return req instanceof ServletWebRequest s ? s.getRequest().getRequestURI() : null;
    }
    private static ResponseEntity<ProblemDetail> json(HttpStatus status, String detalhe, HttpServletRequest req) {
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_PROBLEM_JSON)
            .body(problema(status, detalhe, req.getRequestURI()));
    }

    // Exceções de domínio

    @ExceptionHandler(Erros.Invalido.class)
    public ResponseEntity<ProblemDetail> invalido(Erros.Invalido e, HttpServletRequest req) {
        return json(HttpStatus.BAD_REQUEST, e.getMessage(), req);
    }
    @ExceptionHandler(Erros.NaoAutenticado.class)
    public ResponseEntity<ProblemDetail> naoAutenticado(Erros.NaoAutenticado e, HttpServletRequest req) {
        return json(HttpStatus.UNAUTHORIZED, e.getMessage(), req);
    }
    @ExceptionHandler(Erros.NaoEncontrado.class)
    public ResponseEntity<ProblemDetail> naoEncontrado(Erros.NaoEncontrado e, HttpServletRequest req) {
        return json(HttpStatus.NOT_FOUND, e.getMessage(), req);
    }
    @ExceptionHandler(Erros.Conflito.class)
    public ResponseEntity<ProblemDetail> conflito(Erros.Conflito e, HttpServletRequest req) {
        return json(HttpStatus.CONFLICT, e.getMessage(), req);
    }
    @ExceptionHandler(Erros.MuitasTentativas.class)
    public ResponseEntity<ProblemDetail> muitasTentativas(Erros.MuitasTentativas e, HttpServletRequest req) {
        return json(HttpStatus.TOO_MANY_REQUESTS, e.getMessage(), req);
    }
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ProblemDetail> integridade(DataIntegrityViolationException e, HttpServletRequest req) {
        LOG.warn("Violação de integridade em {}: {}", req.getRequestURI(), e.getMostSpecificCause().getMessage());
        return json(HttpStatus.CONFLICT, "A operação conflita com dados já existentes.", req);
    }
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ProblemDetail> negado(AccessDeniedException e, HttpServletRequest req) {
        return json(HttpStatus.FORBIDDEN, detalhePadrao(HttpStatus.FORBIDDEN), req);
    }
    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ProblemDetail> autenticacao(AuthenticationException e, HttpServletRequest req) {
        return json(HttpStatus.UNAUTHORIZED, detalhePadrao(HttpStatus.UNAUTHORIZED), req);
    }
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> inesperado(Exception e, HttpServletRequest req) {
        LOG.error("Erro inesperado em {} {}", req.getMethod(), req.getRequestURI(), e);
        return json(HttpStatus.INTERNAL_SERVER_ERROR, detalhePadrao(HttpStatus.INTERNAL_SERVER_ERROR), req);
    }

    // Exceções do Spring MVC, traduzidas

    @Override protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest req) {
        var erros = new ArrayList<Map<String, String>>();
        ex.getBindingResult().getFieldErrors().forEach(f -> erros.add(
            Map.of("campo", f.getField(), "motivo", Objects.toString(f.getDefaultMessage(), "Valor inválido."))));
        ex.getBindingResult().getGlobalErrors().forEach(g -> erros.add(
            Map.of("campo", g.getObjectName(), "motivo", Objects.toString(g.getDefaultMessage(), "Valor inválido."))));
        return validacao(erros, headers, req);
    }
    @Override protected ResponseEntity<Object> handleHandlerMethodValidationException(HandlerMethodValidationException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest req) {
        var erros = new ArrayList<Map<String, String>>();
        ex.getParameterValidationResults().forEach(r -> r.getResolvableErrors().forEach(e -> erros.add(
            Map.of("campo", r.getMethodParameter().getParameterName() == null ? "parametro"
                       : r.getMethodParameter().getParameterName(),
                   "motivo", Objects.toString(e.getDefaultMessage(), "Valor inválido.")))));
        return validacao(erros, headers, req);
    }
    private ResponseEntity<Object> validacao(List<Map<String, String>> erros, HttpHeaders headers, WebRequest req) {
        var resumo = new StringJoiner("; ");
        erros.forEach(e -> resumo.add(e.get("campo") + ": " + e.get("motivo")));
        var pd = problema(HttpStatus.BAD_REQUEST,
            erros.isEmpty() ? detalhePadrao(HttpStatus.BAD_REQUEST) : "Dados inválidos. " + resumo, caminho(req));
        pd.setProperty("erros", erros);
        return resposta(pd, headers);
    }
    @Override protected ResponseEntity<Object> handleHttpMessageNotReadable(HttpMessageNotReadableException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest req) {
        return resposta(HttpStatus.BAD_REQUEST,
            "O corpo da requisição está ausente, malformado ou contém campos desconhecidos.", headers, req);
    }
    @Override protected ResponseEntity<Object> handleMissingServletRequestParameter(MissingServletRequestParameterException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest req) {
        return resposta(HttpStatus.BAD_REQUEST, "O parâmetro '" + ex.getParameterName() + "' é obrigatório.", headers, req);
    }
    @Override protected ResponseEntity<Object> handleMissingPathVariable(MissingPathVariableException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest req) {
        return resposta(HttpStatus.BAD_REQUEST, "A variável de caminho '" + ex.getVariableName() + "' é obrigatória.", headers, req);
    }
    @Override protected ResponseEntity<Object> handleTypeMismatch(TypeMismatchException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest req) {
        var nome = ex.getPropertyName() == null ? "informado" : ex.getPropertyName();
        return resposta(HttpStatus.BAD_REQUEST, "O valor do parâmetro '" + nome + "' é inválido.", headers, req);
    }
    @Override protected ResponseEntity<Object> handleHttpRequestMethodNotSupported(HttpRequestMethodNotSupportedException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest req) {
        return resposta(HttpStatus.METHOD_NOT_ALLOWED, "O método " + ex.getMethod() + " não é permitido nesta rota.", headers, req);
    }
    @Override protected ResponseEntity<Object> handleHttpMediaTypeNotSupported(HttpMediaTypeNotSupportedException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest req) {
        return resposta(HttpStatus.UNSUPPORTED_MEDIA_TYPE, detalhePadrao(HttpStatus.UNSUPPORTED_MEDIA_TYPE), headers, req);
    }
    @Override protected ResponseEntity<Object> handleHttpMediaTypeNotAcceptable(HttpMediaTypeNotAcceptableException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest req) {
        return resposta(HttpStatus.NOT_ACCEPTABLE, detalhePadrao(HttpStatus.NOT_ACCEPTABLE), headers, req);
    }
    @Override protected ResponseEntity<Object> handleNoResourceFoundException(NoResourceFoundException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest req) {
        return resposta(HttpStatus.NOT_FOUND, detalhePadrao(HttpStatus.NOT_FOUND), headers, req);
    }
    /** Qualquer outro erro do Spring MVC cai aqui: título e detalhe padrão em português. */
    @Override protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body,
            HttpHeaders headers, HttpStatusCode status, WebRequest req) {
        var http = HttpStatus.resolve(status.value());
        return resposta(http == null ? HttpStatus.INTERNAL_SERVER_ERROR : http, detalhePadrao(status), headers, req);
    }
}
