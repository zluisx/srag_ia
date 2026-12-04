package br.edu.srag.service;

import br.edu.srag.modelo.UsuarioResumo;

import br.edu.srag.excecao.Erros;
import br.edu.srag.repository.OperacaoRepository;
import br.edu.srag.repository.UsuarioRepository;

import java.util.List;
import java.util.Locale;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Regras de negócio da gestão de contas: e-mail único, senha com BCrypt, perfil válido, nunca deixar o
 * sistema sem gestor ativo e não permitir que o gestor desative a própria conta. Toda mudança entra na
 * trilha de auditoria na mesma transação.
 */
@Service
public class UsuarioService {
    private final UsuarioRepository usuarios;
    private final OperacaoRepository operacoes;
    private final BCryptPasswordEncoder bcrypt;
    private final TokenService tokens;

    public UsuarioService(UsuarioRepository usuarios, OperacaoRepository operacoes, BCryptPasswordEncoder bcrypt, TokenService tokens) {
        this.usuarios = usuarios; this.operacoes = operacoes; this.bcrypt = bcrypt; this.tokens = tokens;
    }

    /** Trava a conta alvo e os gestores ativos até o fim da transação: alterações simultâneas não se sobrescrevem. */
    private UsuarioRepository.Travados travar(long id) {
        var t = usuarios.travar(id);
        if (t.alvo().isEmpty()) throw new Erros.NaoEncontrado("Usuário não encontrado.");
        return t;
    }

    public List<UsuarioResumo> listar() { return usuarios.listar(); }

    public UsuarioResumo consultar(long id) {
        return usuarios.resumo(id).orElseThrow(() -> new Erros.NaoEncontrado("Usuário não encontrado."));
    }

    @Transactional
    public UsuarioResumo criar(String emailInformado, String senha, String perfil, long autor) {
        UsuarioRepository.exigirSenhaValida(senha);
        String email = emailInformado.trim().toLowerCase(Locale.ROOT);
        if (usuarios.buscar(email).isPresent()) throw new Erros.Conflito("Já existe um usuário com este e-mail.");
        long id = usuarios.adicionar(email, bcrypt.encode(senha), perfil);
        operacoes.registrar("USUARIO_CRIAR", "USUARIO", id, autor, "perfil=" + perfil);
        return consultar(id);
    }

    @Transactional
    public UsuarioResumo alterarPerfil(long id, String perfil, long autor) {
        var t = travar(id);
        var atual = t.alvo().get();
        if (atual.perfil().equals(perfil)) return atual;
        if (atual.perfil().equals("GESTOR") && atual.ativo() && t.gestoresAtivos() <= 1)
            throw new Erros.Conflito("Não é possível remover o último gestor ativo.");
        usuarios.alterarPerfil(id, perfil);
        operacoes.registrar("USUARIO_PERFIL", "USUARIO", id, autor, atual.perfil() + " para " + perfil);
        return consultar(id);
    }

    @Transactional
    public UsuarioResumo ativar(long id, long autor) {
        var atual = travar(id).alvo().get();
        if (atual.ativo()) return atual;
        usuarios.definirAtivo(id, true);
        operacoes.registrar("USUARIO_ATIVAR", "USUARIO", id, autor, null);
        return consultar(id);
    }

    @Transactional
    public UsuarioResumo desativar(long id, long autor) {
        if (id == autor) {
            consultar(id);
            throw new Erros.Conflito("Você não pode desativar a própria conta.");
        }
        var t = travar(id);
        var atual = t.alvo().get();
        if (!atual.ativo()) return atual;
        if (atual.perfil().equals("GESTOR") && t.gestoresAtivos() <= 1)
            throw new Erros.Conflito("Não é possível desativar o último gestor ativo.");
        usuarios.definirAtivo(id, false);
        // Desativar encerra todas as sessões já: reativar a conta não ressuscita refresh tokens antigos.
        tokens.revogarTodos(id);
        operacoes.registrar("USUARIO_DESATIVAR", "USUARIO", id, autor, null);
        return consultar(id);
    }
}
