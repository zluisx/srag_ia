package br.edu.srag;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import br.edu.srag.excecao.Erros;
import br.edu.srag.modelo.Usuario;
import br.edu.srag.modelo.UsuarioResumo;
import br.edu.srag.repository.OperacaoRepository;
import br.edu.srag.repository.UsuarioRepository;
import br.edu.srag.service.UsuarioService;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

/** Regras da camada de serviço testadas sem HTTP e sem banco: os repositórios são substituídos por mocks. */
class UsuarioServiceTest {
    private UsuarioRepository usuarios;
    private OperacaoRepository operacoes;
    private UsuarioService service;

    @BeforeEach
    void preparar() {
        usuarios = mock(UsuarioRepository.class);
        operacoes = mock(OperacaoRepository.class);
        service = new UsuarioService(usuarios, operacoes, new BCryptPasswordEncoder(4));
    }

    private void existe(long id, String perfil, boolean ativo) {
        when(usuarios.resumo(id)).thenReturn(Optional.of(new UsuarioResumo(id, "u" + id + "@x.com", perfil, ativo)));
    }

    @Test
    void criarGuardaHashBcryptEAuditaSemSenha() {
        when(usuarios.buscar("novo@x.com")).thenReturn(Optional.empty());
        when(usuarios.adicionar(eq("novo@x.com"), argThat(h -> h.startsWith("$2") && !h.contains("senha-segura-123")), eq("OPERADOR")))
            .thenReturn(7L);
        existe(7, "OPERADOR", true);
        var criado = service.criar("  Novo@X.com ", "senha-segura-123", "OPERADOR", 1);
        assertEquals(7, criado.id());
        verify(operacoes).registrar("USUARIO_CRIAR", "USUARIO", 7L, 1L, "perfil=OPERADOR");
    }

    @Test
    void criarComEmailJaCadastradoDaConflito() {
        when(usuarios.buscar("a@x.com")).thenReturn(Optional.of(new Usuario(1, "a@x.com", "h", "GESTOR", true)));
        assertThrows(Erros.Conflito.class, () -> service.criar("a@x.com", "senha-segura-123", "OPERADOR", 1));
        verify(usuarios, never()).adicionar(any(), any(), any());
    }

    @Test
    void criarComSenhaCurtaEhInvalido() {
        assertThrows(Erros.Invalido.class, () -> service.criar("a@x.com", "curta", "OPERADOR", 1));
    }

    @Test
    void naoDesativaAPropriaConta() {
        existe(5, "GESTOR", true);
        assertThrows(Erros.Conflito.class, () -> service.desativar(5, 5));
        verify(usuarios, never()).definirAtivo(anyLong(), anyBoolean());
    }

    @Test
    void naoDesativaOUltimoGestorAtivo() {
        existe(2, "GESTOR", true);
        when(usuarios.gestoresAtivosTravados()).thenReturn(1L);
        assertThrows(Erros.Conflito.class, () -> service.desativar(2, 9));
    }

    @Test
    void naoRebaixaOUltimoGestorAtivo() {
        existe(2, "GESTOR", true);
        when(usuarios.gestoresAtivosTravados()).thenReturn(1L);
        assertThrows(Erros.Conflito.class, () -> service.alterarPerfil(2, "OPERADOR", 9));
        verify(usuarios, never()).alterarPerfil(anyLong(), any());
    }

    @Test
    void desativarContaJaDesativadaNaoMudaNadaNemAudita() {
        existe(3, "OPERADOR", false);
        service.desativar(3, 9);
        verify(usuarios, never()).definirAtivo(anyLong(), anyBoolean());
        verifyNoInteractions(operacoes);
    }

    @Test
    void usuarioInexistenteDaNaoEncontrado() {
        when(usuarios.resumo(99)).thenReturn(Optional.empty());
        assertThrows(Erros.NaoEncontrado.class, () -> service.consultar(99));
    }
}
