package br.edu.srag.service;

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

    public UsuarioService(UsuarioRepository usuarios, OperacaoRepository operacoes, BCryptPasswordEncoder bcrypt) {
        this.usuarios = usuarios; this.operacoes = operacoes; this.bcrypt = bcrypt;
    }

    public List<UsuarioRepository.Resumo> listar() { return usuarios.listar(); }

    public UsuarioRepository.Resumo consultar(long id) {
        return usuarios.resumo(id).orElseThrow(() -> new Erros.NaoEncontrado("Usuário não encontrado."));
    }

    @Transactional
    public UsuarioRepository.Resumo criar(String emailInformado, String senha, String perfil, long autor) {
        UsuarioRepository.exigirSenhaValida(senha);
        String email = emailInformado.trim().toLowerCase(Locale.ROOT);
        if (usuarios.buscar(email).isPresent()) throw new Erros.Conflito("Já existe um usuário com este e-mail.");
        long id = usuarios.adicionar(email, bcrypt.encode(senha), perfil);
        operacoes.registrar("USUARIO_CRIAR", "USUARIO", id, autor, "perfil=" + perfil);
        return consultar(id);
    }

    @Transactional
    public UsuarioRepository.Resumo alterarPerfil(long id, String perfil, long autor) {
        var atual = consultar(id);
        if (atual.perfil().equals(perfil)) return atual;
        if (atual.perfil().equals("GESTOR") && atual.ativo() && usuarios.gestoresAtivosTravados() <= 1)
            throw new Erros.Conflito("Não é possível remover o último gestor ativo.");
        usuarios.alterarPerfil(id, perfil);
        operacoes.registrar("USUARIO_PERFIL", "USUARIO", id, autor, atual.perfil() + " para " + perfil);
        return consultar(id);
    }

    @Transactional
    public UsuarioRepository.Resumo ativar(long id, long autor) {
        var atual = consultar(id);
        if (atual.ativo()) return atual;
        usuarios.definirAtivo(id, true);
        operacoes.registrar("USUARIO_ATIVAR", "USUARIO", id, autor, null);
        return consultar(id);
    }

    @Transactional
    public UsuarioRepository.Resumo desativar(long id, long autor) {
        var atual = consultar(id);
        if (id == autor) throw new Erros.Conflito("Você não pode desativar a própria conta.");
        if (!atual.ativo()) return atual;
        if (atual.perfil().equals("GESTOR") && usuarios.gestoresAtivosTravados() <= 1)
            throw new Erros.Conflito("Não é possível desativar o último gestor ativo.");
        usuarios.definirAtivo(id, false);
        operacoes.registrar("USUARIO_DESATIVAR", "USUARIO", id, autor, null);
        return consultar(id);
    }
}
