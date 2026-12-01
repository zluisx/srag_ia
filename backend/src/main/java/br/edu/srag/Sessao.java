package br.edu.srag;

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
class Sessao {
    record Login(@NotBlank(message="Informe o e-mail.") @Email(message="Informe um e-mail válido.") String email,
                 @NotBlank(message="Informe a senha.") @Size(max=72,message="A senha deve ter no máximo 72 caracteres.") String senha) {}
    record Acesso(String token, String perfil, String email, String refreshToken, long expiraEm) {}
    private final Usuarios usuarios;
    private final Operacoes operacoes;
    private final BCryptPasswordEncoder bcrypt;
    private final Renovacoes renovacoes;
    private final Limites limites;
    private final int limiteRefresh;
    private final String hashFicticio;
    /** Falhas seguidas do mesmo e-mail vindas do mesmo endereço antes do bloqueio (e-mail + IP). */
    private static final int MAX_FALHAS_ORIGEM = 5;
    /**
     * Falhas do mesmo e-mail somando todos os endereços. É bem mais alto que o limite por origem: assim, quem
     * erra a senha de outra pessoa de um único IP só tranca a si mesmo, e quem tenta uma conta a partir de
     * muitos IPs ainda esbarra neste teto.
     */
    private static final int MAX_FALHAS_CONTA = 30;
    private static final long BLOQUEIO_MS = 5 * 60_000L;
    /** Teto de e-mails com falhas registradas. Sem ele, e-mails inventados em série encheriam a memória. */
    private static final int MAX_REGISTROS_FALHA = 10_000;
    private final java.util.concurrent.ConcurrentHashMap<String, long[]> falhasOrigem = new java.util.concurrent.ConcurrentHashMap<>();
    private final java.util.concurrent.ConcurrentHashMap<String, long[]> falhasConta = new java.util.concurrent.ConcurrentHashMap<>();

    /** Há bloqueio quando a chave atingiu o máximo de falhas e a última foi há menos que o tempo de bloqueio. */
    static boolean bloqueado(java.util.concurrent.ConcurrentHashMap<String, long[]> mapa, String chave, int maximo, long agora) {
        var estado = mapa.get(chave);
        return estado != null && estado[0] >= maximo && agora - estado[1] < BLOQUEIO_MS;
    }

    /** Soma uma falha. A contagem recomeça em 1 quando a falha anterior foi há mais que o tempo de bloqueio. */
    static void registrarFalha(java.util.concurrent.ConcurrentHashMap<String, long[]> mapa, String chave, long agora) {
        podarFalhas(mapa, agora, MAX_REGISTROS_FALHA);
        mapa.merge(chave, new long[]{1, agora}, (a, b) -> new long[]{b[1] - a[1] >= BLOQUEIO_MS ? 1 : a[0] + 1, b[1]});
    }

    /**
     * Mantém o mapa de falhas dentro do teto: primeiro descarta o que já expirou e, se ainda estiver cheio,
     * remove os registros mais antigos (10% do teto). Registros recentes, que sustentam bloqueios ativos, ficam.
     */
    static void podarFalhas(java.util.concurrent.ConcurrentHashMap<String, long[]> mapa, long agora, int maximo) {
        if (mapa.size() < maximo) return;
        mapa.entrySet().removeIf(e -> agora - e.getValue()[1] >= BLOQUEIO_MS);
        if (mapa.size() < maximo) return;
        mapa.entrySet().stream()
            .sorted(java.util.Comparator.comparingLong(e -> e.getValue()[1]))
            .limit(Math.max(1, maximo / 10))
            .map(java.util.Map.Entry::getKey)
            .toList()
            .forEach(mapa::remove);
    }

    Sessao(Usuarios usuarios, Operacoes operacoes, BCryptPasswordEncoder bcrypt, Renovacoes renovacoes,
           Limites limites, @org.springframework.beans.factory.annotation.Value("${srag.refresh.limite:30}") int limiteRefresh) {
        this.limites = limites;
        this.limiteRefresh = limiteRefresh;
        this.usuarios = usuarios;
        this.operacoes = operacoes;
        this.bcrypt = bcrypt;
        this.renovacoes = renovacoes;
        this.hashFicticio = bcrypt.encode(java.util.UUID.randomUUID().toString());
    }
    @Bean ApplicationRunner provisionar(Environment env) {
        return args -> {
            for (String perfil : new String[]{"OPERADOR", "GESTOR"}) {
                String email = env.getProperty("SRAG_" + perfil + "_EMAIL", perfil.toLowerCase(Locale.ROOT) + "@demo.local")
                                  .trim().toLowerCase(Locale.ROOT);
                String senha = env.getProperty("SRAG_" + perfil + "_SENHA", "");
                if (usuarios.buscar(email).isPresent() || senha.isBlank()) continue;
                if (senha.length() < 12 || senha.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72)
                    throw new IllegalArgumentException("A senha inicial deve ter pelo menos 12 caracteres e até 72 bytes.");
                usuarios.adicionar(email,bcrypt.encode(senha),perfil);
            }
        };
    }

    record Renovar(@NotBlank(message="Informe o refreshToken.") @Size(max=200,message="refreshToken inválido.") String refreshToken) {}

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
    Acesso refresh(@Valid @RequestBody Renovar corpo, jakarta.servlet.http.HttpServletRequest req,
                   jakarta.servlet.http.HttpServletResponse res) throws JOSEException {
        long espera = limites.consumir("refresh:" + limites.ip(req), limiteRefresh);
        if (espera > 0) {
            res.setHeader("Retry-After", Long.toString(espera));
            throw new Erros.MuitasTentativas("Muitas renovações. Tente novamente em " + espera + " segundos.");
        }
        var par = renovacoes.renovar(corpo.refreshToken());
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
    void logout(@Valid @RequestBody Renovar corpo) {
        renovacoes.encerrar(corpo.refreshToken());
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
    Acesso login(@Valid @RequestBody Login login, jakarta.servlet.http.HttpServletRequest req) throws JOSEException {
        String email = login.email().trim().toLowerCase(Locale.ROOT);
        String origem = email + "|" + limites.ip(req);
        long agora = System.currentTimeMillis();
        if (bloqueado(falhasOrigem, origem, MAX_FALHAS_ORIGEM, agora) || bloqueado(falhasConta, email, MAX_FALHAS_CONTA, agora))
            throw new Erros.MuitasTentativas("Muitas tentativas. Aguarde alguns minutos.");
        var encontrado = usuarios.buscar(email);
        boolean valido = login.senha().getBytes(java.nio.charset.StandardCharsets.UTF_8).length <= 72
            && bcrypt.matches(login.senha(), encontrado.map(u -> u.senha()).orElse(hashFicticio));
        boolean ativo = encontrado.map(Usuarios.Usuario::ativo).orElse(false);
        if (!valido || !ativo) {
            // A trilha guarda o motivo, mas a resposta é sempre a mesma, para não revelar quais contas existem.
            operacoes.registrar("LOGIN_FALHA","SESSAO",encontrado.map(Usuarios.Usuario::id).orElse(null),
                encontrado.map(Usuarios.Usuario::id).orElse(null),
                encontrado.isEmpty() ? "e-mail desconhecido" : !ativo && valido ? "usuário desativado" : "senha incorreta");
            registrarFalha(falhasOrigem, origem, agora);
            registrarFalha(falhasConta, email, agora);
            throw new Erros.NaoAutenticado("E-mail ou senha inválidos.");
        }
        falhasOrigem.remove(origem);
        var u = encontrado.get();
        operacoes.registrar("LOGIN_OK","SESSAO",u.id(),u.id(),null);
        var par = renovacoes.emitir(u);
        return new Acesso(par.token(),u.perfil(),u.email(),par.refreshToken(),par.expiraEm());
    }
}
