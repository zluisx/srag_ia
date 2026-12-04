package br.edu.srag;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import br.edu.srag.excecao.Erros;
import br.edu.srag.modelo.Usuario;
import br.edu.srag.repository.OperacaoRepository;
import br.edu.srag.repository.UsuarioRepository;
import br.edu.srag.service.SessaoService;
import br.edu.srag.service.TokenService;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

/** Regras de autenticação isoladas: BCrypt real, repositórios e emissão de token simulados. */
class SessaoServiceTest {
    private static final BCryptPasswordEncoder BCRYPT = new BCryptPasswordEncoder(4);
    private UsuarioRepository usuarios;
    private OperacaoRepository operacoes;
    private TokenService tokens;
    private SessaoService service;

    @BeforeEach
    void preparar() {
        usuarios = mock(UsuarioRepository.class);
        operacoes = mock(OperacaoRepository.class);
        tokens = mock(TokenService.class);
        service = new SessaoService(usuarios, operacoes, BCRYPT, tokens);
    }

    private Usuario conta(boolean ativo) {
        var u = new Usuario(4, "op@x.com", BCRYPT.encode("senha-correta-1"), "OPERADOR", ativo);
        when(usuarios.buscar("op@x.com")).thenReturn(Optional.of(u));
        return u;
    }

    @Test
    void senhaCorretaEmiteTokensEAuditaLogin() throws Exception {
        var u = conta(true);
        var par = new TokenService.Par("jwt", "refresh", 1800, u);
        when(tokens.emitir(u)).thenReturn(par);
        assertSame(par, service.entrar(" OP@x.com ", "senha-correta-1", "1.1.1.1"));
        verify(operacoes).registrar("LOGIN_OK", "SESSAO", 4L, 4L, null);
    }

    @Test
    void senhaErradaEContaInexistenteDaoAMesmaMensagem() {
        conta(true);
        when(usuarios.buscar("nao@x.com")).thenReturn(Optional.empty());
        var errada = assertThrows(Erros.NaoAutenticado.class, () -> service.entrar("op@x.com", "errada-errada-1", "1.1.1.1"));
        var inexistente = assertThrows(Erros.NaoAutenticado.class, () -> service.entrar("nao@x.com", "qualquer-coisa-1", "1.1.1.1"));
        assertEquals(errada.getMessage(), inexistente.getMessage());
    }

    @Test
    void contaDesativadaNaoEntreMesmoComSenhaCerta() throws Exception {
        conta(false);
        assertThrows(Erros.NaoAutenticado.class, () -> service.entrar("op@x.com", "senha-correta-1", "1.1.1.1"));
        verify(tokens, never()).emitir(any());
        verify(operacoes).registrar(eq("LOGIN_FALHA"), eq("SESSAO"), eq(4L), eq(4L), eq("usuário desativado"));
    }

    @Test
    void aposCincoFalhasDoMesmoOrigemBloqueiaAteComSenhaCerta() throws Exception {
        conta(true);
        for (int i = 0; i < 5; i++)
            assertThrows(Erros.NaoAutenticado.class, () -> service.entrar("op@x.com", "errada-errada-1", "9.9.9.9"));
        assertThrows(Erros.MuitasTentativas.class, () -> service.entrar("op@x.com", "senha-correta-1", "9.9.9.9"));
        verify(tokens, never()).emitir(any());
    }

    @Test
    void senhaMaiorQue72BytesNuncaEhAceita() {
        conta(true);
        assertThrows(Erros.NaoAutenticado.class, () -> service.entrar("op@x.com", "a".repeat(73), "1.1.1.1"));
    }
}
