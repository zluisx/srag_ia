package br.edu.srag.repository;

import br.edu.srag.modelo.Usuario;
import br.edu.srag.modelo.UsuarioResumo;

import br.edu.srag.excecao.Erros;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

@Repository
public class UsuarioRepository {
    private final JdbcClient db;
    public UsuarioRepository(JdbcClient db) { this.db = db; }

    public Optional<Usuario> buscar(String email) {
        return db.sql("SELECT id,email,senha,perfil,ativo FROM usuarios WHERE email=?")
            .param(email).query(Usuario.class).optional();
    }
    public Optional<Usuario> porId(long id) {
        return db.sql("SELECT id,email,senha,perfil,ativo FROM usuarios WHERE id=?")
            .param(id).query(Usuario.class).optional();
    }
    public List<UsuarioResumo> listar() {
        return db.sql("SELECT id,email,perfil,ativo FROM usuarios ORDER BY id").query(UsuarioResumo.class).list();
    }
    public Optional<UsuarioResumo> resumo(long id) {
        return db.sql("SELECT id,email,perfil,ativo FROM usuarios WHERE id=?").param(id).query(UsuarioResumo.class).optional();
    }

    public long adicionar(String email,String senha,String perfil) {
        var chaves = new GeneratedKeyHolder();
        db.sql("INSERT INTO usuarios(email,senha,perfil) VALUES(?,?,?)").params(email,senha,perfil).update(chaves,"ID");
        return Objects.requireNonNull(chaves.getKey()).longValue();
    }
    public void alterarPerfil(long id,String perfil) {
        db.sql("UPDATE usuarios SET perfil=? WHERE id=?").params(perfil,id).update();
    }
    public void definirAtivo(long id,boolean ativo) {
        db.sql("UPDATE usuarios SET ativo=? WHERE id=?").params(ativo,id).update();
    }
    /** Conta gestores ativos travando as linhas, para que dois pedidos simultâneos não removam o último. */
    public long gestoresAtivosTravados() {
        return db.sql("SELECT id FROM usuarios WHERE perfil='GESTOR' AND ativo FOR UPDATE").query(Long.class).list().size();
    }

    /** Regra de senha para contas criadas pela gestão: 12 caracteres ou mais e até 72 bytes (limite do BCrypt). */
    public static void exigirSenhaValida(String senha) {
        if (senha == null || senha.length() < 12
                || senha.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72)
            throw new Erros.Invalido("A senha deve ter pelo menos 12 caracteres e no máximo 72 bytes.");
    }
}
