package br.edu.srag.repository;

import br.edu.srag.excecao.Erros;
import br.edu.srag.util.Paginacao;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Trilha de auditoria das operações (criar, editar, arquivar, prever, revisar, gerir usuários,
 * entrar e exportar). Só insere e consulta. O detalhe é curto e livre de segredos e de dados clínicos.
 */
@Repository
public class OperacaoRepository {
    public record Operacao(long id, String acao, String entidade, Long entidadeId, String usuario,
                    OffsetDateTime instante, String detalhe) {}
    public record Filtro(String acao, String entidade, String email, LocalDate inicio, LocalDate fim) {
        public Filtro {
            Paginacao.conferirPeriodo(inicio, fim);
            if (acao != null && !ACOES.contains(acao)) throw new Erros.Invalido("Ação inválida. Use uma de: " + ACOES + ".");
            if (entidade != null && !ENTIDADES.contains(entidade))
                throw new Erros.Invalido("Entidade inválida. Use uma de: " + ENTIDADES + ".");
        }
    }
    public static final Set<String> ACOES = new TreeSet<>(List.of("LOGIN_OK", "LOGIN_FALHA", "CASO_CRIAR", "CASO_EDITAR",
        "CASO_ARQUIVAR", "PREDICAO_CRIAR", "REVISAO_SOLICITAR", "USUARIO_CRIAR", "USUARIO_PERFIL",
        "USUARIO_ATIVAR", "USUARIO_DESATIVAR", "AUDITORIA_EXPORTAR", "TOKEN_RENOVAR",
        "TOKEN_REUSO_DETECTADO", "LOGOUT"));
    public static final Set<String> ENTIDADES = new TreeSet<>(List.of("SESSAO", "CASO", "PREDICAO", "USUARIO", "AUDITORIA"));
    public static final Map<String, String> CAMPOS = Map.of("id", "o.id", "instante", "o.instante",
        "acao", "o.acao", "entidade", "o.entidade");
    private static final int MAX_DETALHE = 300;

    private final JdbcClient db;
    public OperacaoRepository(JdbcClient db) { this.db = db; }

    /** Grava uma linha. O detalhe é cortado em 300 caracteres e quebras de linha viram espaço. */
    public void registrar(String acao, String entidade, Long entidadeId, Long usuarioId, String detalhe) {
        String d = detalhe == null ? null : detalhe.replaceAll("[\\r\\n\\t]+", " ").trim();
        if (d != null && d.length() > MAX_DETALHE) d = d.substring(0, MAX_DETALHE);
        db.sql("INSERT INTO operacoes_auditoria(acao,entidade,entidade_id,usuario_id,detalhe) VALUES(?,?,?,?,?)")
          .params(acao, entidade, entidadeId, usuarioId, d).update();
    }

    private static final String BASE = """
        FROM operacoes_auditoria o LEFT JOIN usuarios u ON u.id=o.usuario_id WHERE 1=1
        """;
    private Operacao ler(ResultSet rs, int i) throws SQLException {
        return new Operacao(rs.getLong("id"), rs.getString("acao"), rs.getString("entidade"),
            rs.getObject("entidade_id", Long.class), rs.getString("email"),
            rs.getObject("instante", OffsetDateTime.class), rs.getString("detalhe"));
    }
    public Paginacao.Pagina<Operacao> listar(Filtro f, Paginacao.Pedido pedido) {
        var onde = new StringBuilder();
        var args = new ArrayList<Object>();
        if (f.acao() != null) { onde.append(" AND o.acao=?"); args.add(f.acao()); }
        if (f.entidade() != null) { onde.append(" AND o.entidade=?"); args.add(f.entidade()); }
        if (f.email() != null) { onde.append(" AND u.email=?"); args.add(f.email().trim().toLowerCase(Locale.ROOT)); }
        if (f.inicio() != null) { onde.append(" AND o.instante>=?"); args.add(Paginacao.inicioDoDia(f.inicio())); }
        if (f.fim() != null) { onde.append(" AND o.instante<?"); args.add(Paginacao.fimExclusivo(f.fim())); }
        var consulta = new ArrayList<>(args);
        consulta.add(pedido.limite());
        consulta.add(pedido.deslocamento());
        var itens = db.sql("SELECT o.id,o.acao,o.entidade,o.entidade_id,u.email,o.instante,o.detalhe " + BASE + onde
                + pedido.ordem("o.id") + " LIMIT ? OFFSET ?").params(consulta).query(this::ler).list();
        long total = pedido.paginado()
            ? db.sql("SELECT COUNT(*) " + BASE + onde).params(args).query(Long.class).single() : itens.size();
        return new Paginacao.Pagina<>(itens, total, pedido);
    }
}
