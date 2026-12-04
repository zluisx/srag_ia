package br.edu.srag.repository;

import br.edu.srag.util.Paginacao;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import java.sql.Date;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Agregados do painel gerencial. Tudo sai de consultas JPQL com GROUP BY, sem carregar dados de pessoas
 * atendidas. Só o agrupamento por dia usa uma consulta nativa, porque a conversão para o fuso de São Paulo
 * é feita pelo banco.
 */
@Repository
public class PainelRepository {
    public record Totais(long predicoes, long casos, long revisoes) {}
    public record PorUsuario(String email, long total) {}

    private static final String DIA = "CAST(p.instante AT TIME ZONE 'America/Sao_Paulo' AS DATE)";

    @PersistenceContext
    private EntityManager em;

    private record Filtro(String jpql, String nativo, Map<String, Object> params) {}
    private static Filtro filtro(LocalDate inicio, LocalDate fim) {
        var jpql = new StringBuilder();
        var nativo = new StringBuilder();
        var params = new HashMap<String, Object>();
        if (inicio != null) {
            jpql.append(" and p.instante >= :inicio"); nativo.append(" AND p.instante >= :inicio");
            params.put("inicio", Paginacao.inicioDoDia(inicio));
        }
        if (fim != null) {
            jpql.append(" and p.instante < :fim"); nativo.append(" AND p.instante < :fim");
            params.put("fim", Paginacao.fimExclusivo(fim));
        }
        return new Filtro(jpql.toString(), nativo.toString(), params);
    }
    private static <Q extends Query> Q com(Q q, Map<String, Object> params) {
        params.forEach(q::setParameter);
        return q;
    }

    @Transactional(readOnly = true)
    public Totais totais(LocalDate inicio, LocalDate fim) {
        var f = filtro(inicio, fim);
        var linha = com(em.createQuery("select count(p), count(distinct p.caso.id), "
            + "coalesce(sum(case when p.revisao = true then 1 else 0 end), 0) from PredicaoEntity p where 1=1" + f.jpql(),
            Object[].class), f.params()).getSingleResult();
        return new Totais(((Number) linha[0]).longValue(), ((Number) linha[1]).longValue(), ((Number) linha[2]).longValue());
    }

    @Transactional(readOnly = true)
    public Map<String, Long> contagemPorFaixa(LocalDate inicio, LocalDate fim) {
        var f = filtro(inicio, fim);
        var mapa = new HashMap<String, Long>();
        for (Object[] l : com(em.createQuery("select p.faixa, count(p) from PredicaoEntity p where 1=1" + f.jpql()
                + " group by p.faixa", Object[].class), f.params()).getResultList())
            mapa.put((String) l[0], ((Number) l[1]).longValue());
        return mapa;
    }

    @Transactional(readOnly = true)
    public List<PorUsuario> analisesPorUsuario(LocalDate inicio, LocalDate fim) {
        var f = filtro(inicio, fim);
        var lista = new ArrayList<PorUsuario>();
        for (Object[] l : com(em.createQuery("select u.email, count(p) from PredicaoEntity p join p.usuario u where 1=1" + f.jpql()
                + " group by u.email order by count(p) desc, u.email", Object[].class), f.params()).getResultList())
            lista.add(new PorUsuario((String) l[0], ((Number) l[1]).longValue()));
        return lista;
    }

    @Transactional(readOnly = true)
    public TreeMap<LocalDate, Long> contagemPorDia(LocalDate inicio, LocalDate fim) {
        var f = filtro(inicio, fim);
        var mapa = new TreeMap<LocalDate, Long>();
        @SuppressWarnings("unchecked")
        List<Object[]> linhas = com(em.createNativeQuery("SELECT " + DIA + " AS dia, COUNT(*) AS total FROM predicoes p WHERE 1=1"
            + f.nativo() + " GROUP BY " + DIA + " ORDER BY " + DIA), f.params()).getResultList();
        for (Object[] l : linhas) {
            var dia = l[0] instanceof Date d ? d.toLocalDate() : (LocalDate) l[0];
            mapa.put(dia, ((Number) l[1]).longValue());
        }
        return mapa;
    }
}
