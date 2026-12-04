package br.edu.srag.modelo;

import br.edu.srag.excecao.Erros;
import br.edu.srag.util.Paginacao;
import java.time.*;
import java.util.*;
public record FiltroOperacoes(String acao, String entidade, String email, LocalDate inicio, LocalDate fim) {
    public FiltroOperacoes {
        Paginacao.conferirPeriodo(inicio, fim);
        if (acao != null && !ACOES.contains(acao)) throw new Erros.Invalido("Ação inválida. Use uma de: " + ACOES + ".");
        if (entidade != null && !ENTIDADES.contains(entidade))
            throw new Erros.Invalido("Entidade inválida. Use uma de: " + ENTIDADES + ".");
    }

    public static final Set<String> ACOES = new TreeSet<>(List.of("LOGIN_OK", "LOGIN_FALHA", "CASO_CRIAR", "CASO_EDITAR",
        "CASO_ARQUIVAR", "PREDICAO_CRIAR", "REVISAO_SOLICITAR", "USUARIO_CRIAR", "USUARIO_PERFIL",
        "USUARIO_ATIVAR", "USUARIO_DESATIVAR", "AUDITORIA_EXPORTAR", "TOKEN_RENOVAR",
        "TOKEN_REUSO_DETECTADO", "LOGOUT"));
    public static final Set<String> ENTIDADES = new TreeSet<>(List.of("SESSAO", "CASO", "PREDICAO", "USUARIO", "AUDITORIA"));
}
