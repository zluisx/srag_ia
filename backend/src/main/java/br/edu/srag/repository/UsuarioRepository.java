package br.edu.srag.repository;

import br.edu.srag.entidade.UsuarioEntity;
import br.edu.srag.excecao.Erros;
import br.edu.srag.modelo.Usuario;
import br.edu.srag.modelo.UsuarioResumo;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Acesso aos usuários pelo JPA. Devolve records de domínio, nunca a entidade, para a senha não vazar. */
@Repository
public class UsuarioRepository {
    private final UsuarioJpaRepository jpa;
    public UsuarioRepository(UsuarioJpaRepository jpa) { this.jpa = jpa; }

    private static Usuario completo(UsuarioEntity u) {
        return new Usuario(u.getId(), u.getEmail(), u.getSenha(), u.getPerfil(), u.isAtivo());
    }
    private static UsuarioResumo resumo(UsuarioEntity u) {
        return new UsuarioResumo(u.getId(), u.getEmail(), u.getPerfil(), u.isAtivo());
    }

    @Transactional(readOnly = true)
    public Optional<Usuario> buscar(String email) { return jpa.findByEmail(email).map(UsuarioRepository::completo); }
    @Transactional(readOnly = true)
    public Optional<Usuario> porId(long id) { return jpa.findById(id).map(UsuarioRepository::completo); }
    @Transactional(readOnly = true)
    public List<UsuarioResumo> listar() { return jpa.findAllByOrderByIdAsc().stream().map(UsuarioRepository::resumo).toList(); }
    @Transactional(readOnly = true)
    public Optional<UsuarioResumo> resumo(long id) { return jpa.findById(id).map(UsuarioRepository::resumo); }

    @Transactional
    public long adicionar(String email, String senha, String perfil) {
        return jpa.saveAndFlush(new UsuarioEntity(email, senha, perfil)).getId();
    }
    @Transactional
    public void alterarPerfil(long id, String perfil) { jpa.findById(id).ifPresent(u -> u.setPerfil(perfil)); }
    @Transactional
    public void definirAtivo(long id, boolean ativo) { jpa.findById(id).ifPresent(u -> u.setAtivo(ativo)); }

    /** Conta gestores ativos travando as linhas, para que dois pedidos simultâneos não removam o último. */
    @Transactional
    public long gestoresAtivosTravados() { return jpa.gestoresAtivosComBloqueio().size(); }

    /** Usuário alvo (se existir) e total de gestores ativos, com as linhas travadas até o fim da transação. */
    public record Travados(Optional<UsuarioResumo> alvo, long gestoresAtivos) {}

    @Transactional
    public Travados travar(long id) {
        var linhas = jpa.alvoEGestoresAtivosComBloqueio(id);
        var alvo = linhas.stream().filter(u -> u.getId() == id).findFirst().map(UsuarioRepository::resumo);
        long gestores = linhas.stream().filter(u -> u.isAtivo() && "GESTOR".equals(u.getPerfil())).count();
        return new Travados(alvo, gestores);
    }

    /** Regra de senha para contas criadas pela gestão: 12 caracteres ou mais e até 72 bytes (limite do BCrypt). */
    public static void exigirSenhaValida(String senha) {
        if (senha == null || senha.length() < 12
                || senha.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72)
            throw new Erros.Invalido("A senha deve ter pelo menos 12 caracteres e no máximo 72 bytes.");
    }
}
