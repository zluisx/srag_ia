package br.edu.srag;

import java.util.List;
import java.util.Locale;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

/**
 * Gestão de usuários, exclusiva do perfil GESTOR (a regra está em {@link Seguranca}). Nenhuma resposta
 * traz hash de senha. Toda mudança entra na trilha de auditoria. Um usuário desativado perde o acesso
 * na hora, porque o token é conferido no banco a cada requisição.
 */
@RestController
@RequestMapping("/api/usuarios")
@SecurityRequirement(name="jwt")
@Tag(name="Usuários", description="Gestão de contas: listar, criar, alterar perfil, ativar e desativar. Exclusivo do perfil GESTOR.")
class GestaoUsuarios {
    private static final String JSON = "application/json";
    private static final String PERFIS = "OPERADOR|GESTOR";
    private static final String ID_USUARIO = "Identificador do usuário.";

    record Novo(@NotBlank(message="Informe o e-mail.") @Email(message="Informe um e-mail válido.")
                @Size(max=255,message="O e-mail deve ter no máximo 255 caracteres.") String email,
                @NotBlank(message="Informe a senha.")
                @Size(min=12,max=72,message="A senha deve ter entre 12 e 72 caracteres.") String senha,
                @NotBlank(message="Informe o perfil.")
                @Pattern(regexp=PERFIS,message="O perfil deve ser OPERADOR ou GESTOR.") String perfil) {}
    record NovoPerfil(@NotBlank(message="Informe o perfil.")
                      @Pattern(regexp=PERFIS,message="O perfil deve ser OPERADOR ou GESTOR.") String perfil) {}

    private final Usuarios usuarios;
    private final Operacoes operacoes;
    private final BCryptPasswordEncoder bcrypt;
    GestaoUsuarios(Usuarios usuarios, Operacoes operacoes, BCryptPasswordEncoder bcrypt) {
        this.usuarios = usuarios; this.operacoes = operacoes; this.bcrypt = bcrypt;
    }
    private static long autor(Jwt jwt) { return Long.parseLong(jwt.getSubject()); }
    private Usuarios.Resumo existente(long id) {
        return usuarios.resumo(id).orElseThrow(() -> new Erros.NaoEncontrado("Usuário não encontrado."));
    }

    @GetMapping
    @Operation(summary="Listar usuários", description="Lista todas as contas, da mais antiga à mais recente, sem hash de senha.")
    @ApiResponse(responseCode="200", description="Usuários cadastrados.",
        content=@Content(mediaType=JSON, array=@ArraySchema(schema=@Schema(implementation=Usuarios.Resumo.class)),
            examples=@ExampleObject(name="Usuários", value=Docs.USUARIOS)))
    @Docs.Erro401 @Docs.Erro403 @Docs.Erro429
    public List<Usuarios.Resumo> listar() { return usuarios.listar(); }

    @GetMapping("/{id}")
    @Operation(summary="Consultar um usuário", description="Devolve os dados públicos de uma conta.")
    @ApiResponse(responseCode="200", description="Usuário encontrado.",
        content=@Content(mediaType=JSON, schema=@Schema(implementation=Usuarios.Resumo.class),
            examples=@ExampleObject(name="Usuário", value=Docs.USUARIO)))
    @Docs.Erro401 @Docs.Erro403 @Docs.Erro404 @Docs.Erro429
    public Usuarios.Resumo consultar(@PathVariable @Parameter(description=ID_USUARIO, example="2") long id) { return existente(id); }

    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary="Criar usuário",
        description="Cria uma conta ativa. A senha precisa ter de 12 a 72 caracteres (e no máximo 72 bytes) e é guardada com BCrypt. O perfil é OPERADOR ou GESTOR. E-mail já cadastrado responde 409.",
        requestBody=@io.swagger.v3.oas.annotations.parameters.RequestBody(required=true, description="Dados da nova conta.",
            content=@Content(mediaType=JSON, schema=@Schema(implementation=Novo.class),
                examples=@ExampleObject(name="Novo usuário", value=Docs.USUARIO_REQ))))
    @ApiResponse(responseCode="201", description="Usuário criado.",
        content=@Content(mediaType=JSON, schema=@Schema(implementation=Usuarios.Resumo.class),
            examples=@ExampleObject(name="Usuário", value=Docs.USUARIO)))
    @Docs.Erro400 @Docs.Erro401 @Docs.Erro403 @Docs.Erro409 @Docs.Erro429
    @Transactional
    public Usuarios.Resumo criar(@Valid @RequestBody Novo corpo, @AuthenticationPrincipal @Parameter(hidden=true) Jwt jwt) {
        Usuarios.exigirSenhaValida(corpo.senha());
        String email = corpo.email().trim().toLowerCase(Locale.ROOT);
        if (usuarios.buscar(email).isPresent()) throw new Erros.Conflito("Já existe um usuário com este e-mail.");
        long id = usuarios.adicionar(email, bcrypt.encode(corpo.senha()), corpo.perfil());
        operacoes.registrar("USUARIO_CRIAR", "USUARIO", id, autor(jwt), "perfil=" + corpo.perfil());
        return existente(id);
    }

    @PutMapping("/{id}/perfil")
    @Operation(summary="Alterar o perfil de um usuário",
        description="Troca o perfil entre OPERADOR e GESTOR. Remover o último gestor ativo responde 409. A troca vale na hora, mesmo para tokens já emitidos.",
        requestBody=@io.swagger.v3.oas.annotations.parameters.RequestBody(required=true, description="Novo perfil.",
            content=@Content(mediaType=JSON, schema=@Schema(implementation=NovoPerfil.class),
                examples=@ExampleObject(name="Perfil", value=Docs.PERFIL_REQ))))
    @ApiResponse(responseCode="200", description="Usuário atualizado.",
        content=@Content(mediaType=JSON, schema=@Schema(implementation=Usuarios.Resumo.class),
            examples=@ExampleObject(name="Usuário", value=Docs.USUARIO)))
    @Docs.Erro400 @Docs.Erro401 @Docs.Erro403 @Docs.Erro404 @Docs.Erro409 @Docs.Erro429
    @Transactional
    public Usuarios.Resumo alterarPerfil(@PathVariable @Parameter(description=ID_USUARIO, example="2") long id,
            @Valid @RequestBody NovoPerfil corpo, @AuthenticationPrincipal @Parameter(hidden=true) Jwt jwt) {
        var atual = existente(id);
        if (atual.perfil().equals(corpo.perfil())) return atual;
        if (atual.perfil().equals("GESTOR") && atual.ativo() && usuarios.gestoresAtivosTravados() <= 1)
            throw new Erros.Conflito("Não é possível remover o último gestor ativo.");
        usuarios.alterarPerfil(id, corpo.perfil());
        operacoes.registrar("USUARIO_PERFIL", "USUARIO", id, autor(jwt), atual.perfil() + " para " + corpo.perfil());
        return existente(id);
    }

    @PutMapping("/{id}/ativar")
    @Operation(summary="Ativar um usuário", description="Reativa uma conta desativada. Se já estiver ativa, não muda nada.")
    @ApiResponse(responseCode="200", description="Usuário ativo.",
        content=@Content(mediaType=JSON, schema=@Schema(implementation=Usuarios.Resumo.class),
            examples=@ExampleObject(name="Usuário", value=Docs.USUARIO)))
    @Docs.Erro401 @Docs.Erro403 @Docs.Erro404 @Docs.Erro429
    @Transactional
    public Usuarios.Resumo ativar(@PathVariable @Parameter(description=ID_USUARIO, example="2") long id,
            @AuthenticationPrincipal @Parameter(hidden=true) Jwt jwt) {
        var atual = existente(id);
        if (atual.ativo()) return atual;
        usuarios.definirAtivo(id, true);
        operacoes.registrar("USUARIO_ATIVAR", "USUARIO", id, autor(jwt), null);
        return existente(id);
    }

    @PutMapping("/{id}/desativar")
    @Operation(summary="Desativar um usuário",
        description="Bloqueia o login e invalida os tokens já emitidos. Não é possível desativar a si mesmo nem o último gestor ativo (409). Se já estiver desativada, não muda nada.")
    @ApiResponse(responseCode="200", description="Usuário desativado.",
        content=@Content(mediaType=JSON, schema=@Schema(implementation=Usuarios.Resumo.class),
            examples=@ExampleObject(name="Usuário", value=Docs.USUARIO)))
    @Docs.Erro401 @Docs.Erro403 @Docs.Erro404 @Docs.Erro409 @Docs.Erro429
    @Transactional
    public Usuarios.Resumo desativar(@PathVariable @Parameter(description=ID_USUARIO, example="2") long id,
            @AuthenticationPrincipal @Parameter(hidden=true) Jwt jwt) {
        var atual = existente(id);
        if (id == autor(jwt)) throw new Erros.Conflito("Você não pode desativar a própria conta.");
        if (!atual.ativo()) return atual;
        if (atual.perfil().equals("GESTOR") && usuarios.gestoresAtivosTravados() <= 1)
            throw new Erros.Conflito("Não é possível desativar o último gestor ativo.");
        usuarios.definirAtivo(id, false);
        operacoes.registrar("USUARIO_DESATIVAR", "USUARIO", id, autor(jwt), null);
        return existente(id);
    }
}
