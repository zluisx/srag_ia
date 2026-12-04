package br.edu.srag.controller;

import br.edu.srag.config.Docs;
import br.edu.srag.config.Limites;
import br.edu.srag.excecao.Erros;
import br.edu.srag.service.SessaoService;

import java.util.Locale;
import com.nimbusds.jose.JOSEException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api")
public class SessaoController {
    public record Login(@NotBlank(message="Informe o e-mail.") @Email(message="Informe um e-mail válido.") String email,
                 @NotBlank(message="Informe a senha.") @Size(max=72,message="A senha deve ter no máximo 72 caracteres.") String senha) {}
    public record Acesso(String token, String perfil, String email, String refreshToken, long expiraEm) {}
    private final SessaoService service;
    private final Limites limites;
    private final int limiteRefresh;

    public SessaoController(SessaoService service, Limites limites,
           @org.springframework.beans.factory.annotation.Value("${srag.refresh.limite:30}") int limiteRefresh) {
        this.service = service;
        this.limites = limites;
        this.limiteRefresh = limiteRefresh;
    }

    public record Renovar(@NotBlank(message="Informe o refreshToken.") @Size(max=200,message="refreshToken inválido.") String refreshToken) {}

    @PostMapping("/refresh") @Tag(name="Sessão") @SecurityRequirements
    @Operation(summary="Renovar a sessão com o refresh token e obter um novo par de tokens",
        description="Rota pública, com limite de uso por IP (srag.refresh.limite, padrão 30 por janela). Não envie o cabeçalho Authorization. O refresh token é de uso único: o antigo é revogado e um novo é devolvido. Se um token já usado for reapresentado, todos os refresh tokens do usuário são revogados (suspeita de roubo) e é preciso entrar de novo. Usuário desativado, token expirado, revogado ou desconhecido recebem o mesmo 401. A renovação é registrada na trilha de auditoria.",
        requestBody=@io.swagger.v3.oas.annotations.parameters.RequestBody(required=true, description="Refresh token recebido no login ou na última renovação.",
            content=@Content(mediaType="application/json", schema=@Schema(implementation=Renovar.class),
                examples=@ExampleObject(name="Renovar", value=Docs.REFRESH_REQ))))
    @ApiResponse(responseCode="200", description="Novo par de tokens. Descarte o refresh token anterior.",
        content=@Content(mediaType="application/json", schema=@Schema(implementation=Acesso.class),
            examples=@ExampleObject(name="Acesso", value=Docs.REFRESH_RES)))
    @Docs.Erro400 @Docs.Erro401 @Docs.Erro429
    public Acesso refresh(@Valid @RequestBody Renovar corpo, jakarta.servlet.http.HttpServletRequest req,
                   jakarta.servlet.http.HttpServletResponse res) throws JOSEException {
        long espera = limites.consumir("refresh:" + limites.ip(req), limiteRefresh);
        if (espera > 0) {
            res.setHeader("Retry-After", Long.toString(espera));
            throw new Erros.MuitasTentativas("Muitas renovações. Tente novamente em " + espera + " segundos.");
        }
        var par = service.renovar(corpo.refreshToken());
        return new Acesso(par.token(),par.usuario().perfil(),par.usuario().email(),par.refreshToken(),par.expiraEm());
    }

    @PostMapping("/logout") @Tag(name="Sessão") @SecurityRequirements
    @Operation(summary="Encerrar a sessão revogando o refresh token",
        description="Rota pública: quem possui o refresh token pode revogá-lo, mesmo com o token de acesso já expirado. Idempotente, devolve 204 inclusive para token desconhecido. O token de acesso JWT já emitido continua válido até expirar (no máximo 30 minutos), pois é stateless. O cliente deve descartá-lo.",
        requestBody=@io.swagger.v3.oas.annotations.parameters.RequestBody(required=true, description="Refresh token da sessão a encerrar.",
            content=@Content(mediaType="application/json", schema=@Schema(implementation=Renovar.class),
                examples=@ExampleObject(name="Logout", value=Docs.REFRESH_REQ))))
    @ApiResponse(responseCode="204", description="Sessão encerrada.")
    @Docs.Erro400 @Docs.Erro429
    @org.springframework.web.bind.annotation.ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
    public void logout(@Valid @RequestBody Renovar corpo) {
        service.encerrar(corpo.refreshToken());
    }

    @PostMapping("/login") @Tag(name="Sessão") @SecurityRequirements
    @Operation(summary="Entrar por e-mail e senha e obter o JWT de acesso (30 minutos) e o refresh token",
        description="Rota pública. Devolve também o refreshToken (opaco, uso único, 7 dias por padrão), para renovar a sessão em POST /api/refresh. Após 5 falhas seguidas para o mesmo e-mail a partir do mesmo endereço (ou 30 falhas para o e-mail, somando todos os endereços), o login fica bloqueado por 5 minutos para essa origem (ou para o e-mail). Usuários desativados não entram. Tentativas bem-sucedidas e falhas são registradas na trilha de auditoria, sem senha.",
        requestBody=@io.swagger.v3.oas.annotations.parameters.RequestBody(required=true, description="Credenciais do usuário.",
            content=@Content(mediaType="application/json", schema=@Schema(implementation=Login.class),
                examples=@ExampleObject(name="Login", value=Docs.LOGIN_REQ))))
    @ApiResponse(responseCode="200", description="Login válido. Use o token no cabeçalho Authorization: Bearer.",
        content=@Content(mediaType="application/json", schema=@Schema(implementation=Acesso.class),
            examples=@ExampleObject(name="Acesso", value=Docs.LOGIN_RES)))
    @Docs.Erro400 @Docs.Erro401 @Docs.Erro429
    public Acesso login(@Valid @RequestBody Login login, jakarta.servlet.http.HttpServletRequest req) throws JOSEException {
        var par = service.entrar(login.email(), login.senha(), limites.ip(req));
        return new Acesso(par.token(),par.usuario().perfil(),par.usuario().email(),par.refreshToken(),par.expiraEm());
    }
}
