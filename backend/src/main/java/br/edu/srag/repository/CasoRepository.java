package br.edu.srag.repository;

import br.edu.srag.excecao.Erros;
import br.edu.srag.service.ModeloService;
import br.edu.srag.util.Paginacao;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.ObjectMapper;

@Repository
public class CasoRepository {
    public record Caso(long id, ModeloService.Entrada entrada) {}
    public record Predicao(long id, long caso, String usuario, OffsetDateTime instante, ModeloService.Entrada entrada,
                    ModeloService.Resultado resultado, boolean revisao) {}
    private final JdbcClient db;
    private final ObjectMapper json;
    public CasoRepository(JdbcClient db, ObjectMapper json) { this.db=db; this.json=json; }

    private long inserir(String sql, Object... parametros) {
        var chaves = new GeneratedKeyHolder();
        db.sql(sql).params(parametros).update(chaves, "ID");
        return Objects.requireNonNull(chaves.getKey()).longValue();
    }
    private Caso lerCaso(ResultSet rs, int i) throws SQLException {
        return new Caso(rs.getLong("id"),json.readValue(rs.getString("entrada"),ModeloService.Entrada.class));
    }
    public Caso criar(long usuario, ModeloService.Entrada entrada) {
        return new Caso(inserir("INSERT INTO casos(usuario_id,entrada) VALUES(?,?)", usuario,
                     json.writeValueAsString(entrada)), entrada);
    }
    public static final Map<String,String> CAMPOS_CASO = Map.of("id","id");
    public static final Map<String,String> CAMPOS_PREDICAO = Map.of("id","p.id","instante","p.instante","faixa","p.faixa","caso","p.caso_id");
    public static final int TETO_EXPORTACAO = 10_000;

    public Paginacao.Pagina<Caso> casos(long usuario, Paginacao.Pedido pedido) {
        var itens = db.sql("SELECT id,entrada FROM casos WHERE usuario_id=? AND NOT excluido"+pedido.ordem("id")+" LIMIT ? OFFSET ?")
                 .params(usuario,pedido.limite(),pedido.deslocamento()).query(this::lerCaso).list();
        long total = pedido.paginado()
            ? db.sql("SELECT COUNT(*) FROM casos WHERE usuario_id=? AND NOT excluido").param(usuario).query(Long.class).single()
            : itens.size();
        return new Paginacao.Pagina<>(itens,total,pedido);
    }
    public Caso caso(long id, long usuario, boolean bloquear) {
        return db.sql("SELECT id,entrada FROM casos WHERE id=? AND usuario_id=? AND NOT excluido"
                 + (bloquear ? " FOR UPDATE" : "")).params(id,usuario).query(this::lerCaso).optional()
                 .orElseThrow(CasoRepository::ausente);
    }
    /** Indica se o registro é do solicitante e já foi arquivado (exclusão lógica). */
    public boolean arquivado(long id, long usuario) {
        return db.sql("SELECT COUNT(*) FROM casos WHERE id=? AND usuario_id=? AND excluido")
                 .params(id,usuario).query(Long.class).single() > 0;
    }
    public void editar(long id, long usuario, ModeloService.Entrada entrada) {
        conferirCaso(db.sql("UPDATE casos SET entrada=? WHERE id=? AND usuario_id=? AND NOT excluido")
                   .params(json.writeValueAsString(entrada),id,usuario).update(),id,usuario,"editado");
    }
    public void excluir(long id,long usuario) {
        conferirCaso(db.sql("UPDATE casos SET excluido=TRUE, excluido_em=CURRENT_TIMESTAMP, excluido_por=? WHERE id=? AND usuario_id=? AND NOT excluido")
                   .params(usuario,id,usuario).update(),id,usuario,"arquivado de novo");
    }
    public long salvarPredicao(Caso caso, long usuario, ModeloService.Resultado resultado) {
        return inserir("""
            INSERT INTO predicoes(caso_id,usuario_id,entrada,resultado,faixa,versao,instante)
            VALUES(?,?,?,?,?,?,CURRENT_TIMESTAMP)
            """,caso.id(),usuario,json.writeValueAsString(caso.entrada()),json.writeValueAsString(resultado),
            resultado.faixa(),resultado.versao());
    }
    private static final String HISTORICO = """
        SELECT p.id,p.caso_id,u.email,p.instante,p.entrada,p.resultado,p.revisao
        FROM predicoes p JOIN usuarios u ON u.id=p.usuario_id WHERE 1=1
        """;
    private Predicao lerPredicao(ResultSet rs, int i) throws SQLException {
        return new Predicao(rs.getLong("id"),rs.getLong("caso_id"),rs.getString("email"),
            rs.getObject("instante",OffsetDateTime.class),json.readValue(rs.getString("entrada"),ModeloService.Entrada.class),
            json.readValue(rs.getString("resultado"),ModeloService.Resultado.class),rs.getBoolean("revisao"));
    }
    public Predicao predicao(long id, long usuario) {
        return db.sql(HISTORICO + " AND p.id=? AND p.usuario_id=?").params(id,usuario)
                 .query(this::lerPredicao).optional().orElseThrow(CasoRepository::ausente);
    }
    /** Filtros do histórico. dono limita às predições do próprio usuário; os demais são opcionais. */
    public record Filtro(Long dono, Long caso, String email, String faixa, LocalDate inicio, LocalDate fim) {
        public Filtro {
            Paginacao.conferirPeriodo(inicio, fim);
            if (faixa != null && !List.of("Baixo","Médio","Alto").contains(faixa))
                throw new Erros.Invalido("Faixa de risco inválida.");
        }
    }
    private record Onde(String sql, List<Object> args) {}
    private static Onde onde(Filtro f) {
        var sql = new StringBuilder();
        var args = new ArrayList<Object>();
        if (f.dono()!=null) { sql.append(" AND p.usuario_id=?"); args.add(f.dono()); }
        if (f.caso()!=null) { sql.append(" AND p.caso_id=?"); args.add(f.caso()); }
        if (f.email()!=null) { sql.append(" AND u.email=?"); args.add(f.email().trim().toLowerCase(Locale.ROOT)); }
        if (f.faixa()!=null) { sql.append(" AND p.faixa=?"); args.add(f.faixa()); }
        if (f.inicio()!=null) { sql.append(" AND p.instante>=?"); args.add(Paginacao.inicioDoDia(f.inicio())); }
        if (f.fim()!=null) { sql.append(" AND p.instante<?"); args.add(Paginacao.fimExclusivo(f.fim())); }
        return new Onde(sql.toString(),args);
    }
    public Paginacao.Pagina<Predicao> historico(Filtro f, Paginacao.Pedido pedido) {
        var o = onde(f);
        var args = new ArrayList<>(o.args());
        args.add(pedido.limite());
        args.add(pedido.deslocamento());
        var itens = db.sql(HISTORICO+o.sql()+pedido.ordem("p.id")+" LIMIT ? OFFSET ?").params(args)
                      .query(this::lerPredicao).list();
        long total = pedido.paginado()
            ? db.sql("SELECT COUNT(*) FROM predicoes p JOIN usuarios u ON u.id=p.usuario_id WHERE 1=1"+o.sql())
                .params(o.args()).query(Long.class).single()
            : itens.size();
        return new Paginacao.Pagina<>(itens,total,pedido);
    }
    /** Predições para exportação, mais recentes primeiro, até {@link #TETO_EXPORTACAO} linhas. */
    public List<Predicao> exportar(Filtro f) {
        var o = onde(f);
        var args = new ArrayList<>(o.args());
        args.add(TETO_EXPORTACAO);
        return db.sql(HISTORICO+o.sql()+" ORDER BY p.id DESC LIMIT ?").params(args).query(this::lerPredicao).list();
    }
    public void revisar(long id, long usuario) {
        conferir(db.sql("UPDATE predicoes SET revisao=TRUE WHERE id=? AND usuario_id=?")
                   .params(id,usuario).update());
    }
    public static Erros.NaoEncontrado ausente() { return new Erros.NaoEncontrado("Registro não encontrado."); }
    private static void conferir(int alterados) { if (alterados==0) throw ausente(); }
    /** Sem linhas alteradas: 409 se o caso do solicitante já está arquivado, 404 nos demais casos. */
    private void conferirCaso(int alterados, long id, long usuario, String acao) {
        if (alterados>0) return;
        if (arquivado(id,usuario))
            throw new Erros.Conflito("O registro já está arquivado e não pode ser "+acao+".");
        throw ausente();
    }
}
