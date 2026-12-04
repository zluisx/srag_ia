package br.edu.srag.service;

import br.edu.srag.excecao.Erros;
import br.edu.srag.repository.OperacaoRepository;
import br.edu.srag.repository.UsuarioRepository;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Date;
import java.util.HexFormat;
import java.util.Objects;
import java.util.Optional;
import javax.crypto.SecretKey;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Emissão do par de tokens (acesso JWT curto e refresh token opaco) e a rotação do refresh token.
 * <p>
 * O refresh token tem 256 bits de SecureRandom, em Base64 sem preenchimento. O banco guarda apenas o hash
 * SHA-256 em hexadecimal, então um vazamento da tabela não revela tokens utilizáveis. Cada renovação
 * revoga o token usado e grava o substituto em substituido_por. Se um token já usado voltar a aparecer,
 * a hipótese é roubo: todos os refresh tokens ativos do usuário são revogados. Os tokens de acesso já
 * emitidos não são revogáveis (são stateless) e valem até expirar, no máximo srag.jwt.validade-segundos.
 * <p>
 * Propriedades: srag.jwt.validade-segundos (padrão 1800, acesso) e srag.refresh.validade-dias (padrão 7).
 */
@Service
public class TokenService {
    /** Par emitido ao cliente. expiraEm é a validade do token de acesso, em segundos. */
    public record Par(String token, String refreshToken, long expiraEm, UsuarioRepository.Usuario usuario) {}
    private record Linha(long id, long usuarioId, OffsetDateTime expiraEm, OffsetDateTime revogadoEm, Long substituidoPor) {}
    private record Saida(String erro, UsuarioRepository.Usuario usuario, String refresh) {}
    private record Criado(long id, String valor) {}

    public static final String INVALIDO = "Sessão inválida ou expirada. Entre novamente.";
    private static final SecureRandom ALEATORIO = new SecureRandom();
    private static final int RETENCAO_DIAS = 30;

    private final JdbcClient db;
    private final UsuarioRepository usuarios;
    private final OperacaoRepository operacoes;
    private final SecretKey chave;
    private final TransactionTemplate transacao;
    private final long acessoSegundos;
    private final Duration validadeRefresh;

    public TokenService(JdbcClient db, UsuarioRepository usuarios, OperacaoRepository operacoes, SecretKey chave, TransactionTemplate transacao,
               @Value("${srag.jwt.validade-segundos:1800}") long acessoSegundos,
               @Value("${srag.refresh.validade-dias:7}") long refreshDias) {
        this.db = db; this.usuarios = usuarios; this.operacoes = operacoes; this.chave = chave; this.transacao = transacao;
        this.acessoSegundos = Math.max(60, acessoSegundos);
        this.validadeRefresh = Duration.ofDays(Math.max(1, refreshDias));
    }

    /** Emite um novo par para o usuário (login). */
    public Par emitir(UsuarioRepository.Usuario u) throws JOSEException {
        String refresh = transacao.execute(s -> criarRefresh(u.id()).valor());
        return new Par(jwt(u), refresh, acessoSegundos, u);
    }

    /** Troca um refresh token válido por um novo par, revogando o antigo. Falhas viram 401 sem detalhar o motivo. */
    public Par renovar(String bruto) throws JOSEException {
        var saida = Objects.requireNonNull(transacao.execute(s -> rotacionar(bruto)));
        if (saida.erro() != null) throw new Erros.NaoAutenticado(saida.erro());
        return new Par(jwt(saida.usuario()), saida.refresh(), acessoSegundos, saida.usuario());
    }

    /** Revoga o refresh token informado. Idempotente: valor desconhecido ou já revogado não é erro. */
    public void encerrar(String bruto) {
        transacao.executeWithoutResult(s -> {
            var achado = buscarTravado(bruto);
            if (achado.isEmpty() || achado.get().revogadoEm() != null) return;
            db.sql("UPDATE refresh_tokens SET revogado_em=CURRENT_TIMESTAMP WHERE id=?").param(achado.get().id()).update();
            operacoes.registrar("LOGOUT", "SESSAO", achado.get().usuarioId(), achado.get().usuarioId(), null);
        });
    }

    private Saida rotacionar(String bruto) {
        var achado = buscarTravado(bruto);
        if (achado.isEmpty()) return new Saida(INVALIDO, null, null);
        var t = achado.get();
        if (t.revogadoEm() != null) {
            if (t.substituidoPor() != null) {
                // Token já rotacionado reapareceu: possível roubo. Revoga a cadeia inteira do usuário.
                revogarTodos(t.usuarioId());
                operacoes.registrar("TOKEN_REUSO_DETECTADO", "SESSAO", t.usuarioId(), t.usuarioId(),
                    "refresh token reutilizado; sessões do usuário revogadas");
            }
            return new Saida(INVALIDO, null, null);
        }
        if (t.expiraEm().isBefore(OffsetDateTime.now())) return new Saida(INVALIDO, null, null);
        Optional<UsuarioRepository.Usuario> u = usuarios.porId(t.usuarioId());
        if (u.isEmpty() || !u.get().ativo()) {
            revogarTodos(t.usuarioId());
            return new Saida(INVALIDO, null, null);
        }
        var novo = criarRefresh(t.usuarioId());
        db.sql("UPDATE refresh_tokens SET revogado_em=CURRENT_TIMESTAMP, substituido_por=? WHERE id=?")
          .params(novo.id(), t.id()).update();
        operacoes.registrar("TOKEN_RENOVAR", "SESSAO", t.usuarioId(), t.usuarioId(), null);
        return new Saida(null, u.get(), novo.valor());
    }

    private Criado criarRefresh(long usuarioId) {
        var bytes = new byte[32];
        ALEATORIO.nextBytes(bytes);
        String valor = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        var agora = OffsetDateTime.now(ZoneOffset.UTC);
        var chaves = new GeneratedKeyHolder();
        db.sql("INSERT INTO refresh_tokens(usuario_id,hash,expira_em) VALUES(?,?,?)")
          .params(usuarioId, hash(valor), agora.plus(validadeRefresh)).update(chaves, "ID");
        // Limpeza oportunista: linhas vencidas há mais de 30 dias não servem nem para detectar reuso.
        db.sql("DELETE FROM refresh_tokens WHERE expira_em<?").param(agora.minusDays(RETENCAO_DIAS)).update();
        return new Criado(Objects.requireNonNull(chaves.getKey()).longValue(), valor);
    }

    private Optional<Linha> buscarTravado(String bruto) {
        if (bruto == null || bruto.isBlank() || bruto.length() > 200) return Optional.empty();
        return db.sql("SELECT id,usuario_id,expira_em,revogado_em,substituido_por FROM refresh_tokens WHERE hash=? FOR UPDATE")
            .param(hash(bruto)).query((rs, i) -> new Linha(rs.getLong("id"), rs.getLong("usuario_id"),
                rs.getObject("expira_em", OffsetDateTime.class), rs.getObject("revogado_em", OffsetDateTime.class),
                rs.getObject("substituido_por", Long.class))).optional();
    }

    /** Revoga todos os refresh tokens ativos do usuário (reuso detectado ou conta desativada). */
    public void revogarTodos(long usuarioId) {
        db.sql("UPDATE refresh_tokens SET revogado_em=CURRENT_TIMESTAMP WHERE usuario_id=? AND revogado_em IS NULL")
          .param(usuarioId).update();
    }

    private String jwt(UsuarioRepository.Usuario u) throws JOSEException {
        var agora = Instant.now();
        var claims = new JWTClaimsSet.Builder().issuer("regulacao-srag").subject(Long.toString(u.id()))
            .claim("scope", u.perfil()).issueTime(Date.from(agora))
            .expirationTime(Date.from(agora.plusSeconds(acessoSegundos))).build();
        var jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
        jwt.sign(new MACSigner(chave));
        return jwt.serialize();
    }

    public static String hash(String valor) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(valor.getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
