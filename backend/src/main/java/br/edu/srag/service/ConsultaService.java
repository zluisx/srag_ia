package br.edu.srag.service;

import br.edu.srag.config.Caches;
import br.edu.srag.util.Paginacao;

import java.time.LocalDate;
import java.util.*;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;

/**
 * ConsultaService frequentes que podem ser guardadas em cache. Veja {@link Caches} para o motivo de cada
 * item ser cacheável e para a lista do que nunca é cacheado (dados individuais).
 */
@Service
public class ConsultaService {
    public record Periodo(LocalDate inicio, LocalDate fim) {}
    public record PorFaixa(String faixa, long total, double percentual) {}
    public record PorUsuario(String usuario, long total) {}
    public record PorDia(LocalDate data, long total) {}
    public record Painel(Periodo periodo, long totalRegistrosAnalisados, long totalPredicoes, long pedidosRevisao,
                  List<PorFaixa> predicoesPorFaixa, List<PorUsuario> analisesPorUsuario, List<PorDia> evolucaoPorDia) {}

    private static final List<String> FAIXAS = List.of("Baixo", "Médio", "Alto");
    private static final long MAX_DIAS_PREENCHIDOS = 366;
    private static final String DIA = "CAST(p.instante AT TIME ZONE 'America/Sao_Paulo' AS DATE)";

    private final JdbcClient db;
    private final ModeloService modelo;
    public ConsultaService(JdbcClient db, ModeloService modelo) { this.db = db; this.modelo = modelo; }

    /** Metadados públicos do modelo. A chave é fixa porque o conteúdo só muda com novo deploy. */
    @Cacheable(Caches.MODELO)
    public JsonNode modelo() { return modelo.meta; }

    /**
     * Painel gerencial. Só agregados em SQL (GROUP BY), sem dados de pessoas atendidas. O cache é
     * esvaziado quando surge uma predição ou um pedido de revisão. A chave inclui o período.
     */
    @Cacheable(value = Caches.PAINEL, key = "#inicio + '|' + #fim")
    public Painel painel(LocalDate inicio, LocalDate fim) {
        Paginacao.conferirPeriodo(inicio, fim);
        var onde = new StringBuilder();
        var args = new ArrayList<Object>();
        if (inicio != null) { onde.append(" AND p.instante>=?"); args.add(Paginacao.inicioDoDia(inicio)); }
        if (fim != null) { onde.append(" AND p.instante<?"); args.add(Paginacao.fimExclusivo(fim)); }
        String filtro = onde.toString();

        var totais = db.sql("SELECT COUNT(*) AS total, COUNT(DISTINCT p.caso_id) AS casos, "
                + "COALESCE(SUM(CASE WHEN p.revisao THEN 1 ELSE 0 END),0) AS revisoes FROM predicoes p WHERE 1=1" + filtro)
            .params(args).query((rs, i) -> new long[]{rs.getLong("total"), rs.getLong("casos"), rs.getLong("revisoes")}).single();
        long totalPredicoes = totais[0];

        var contagem = new HashMap<String, Long>();
        db.sql("SELECT p.faixa AS faixa, COUNT(*) AS total FROM predicoes p WHERE 1=1" + filtro + " GROUP BY p.faixa")
            .params(args).query((rs, i) -> contagem.put(rs.getString("faixa"), rs.getLong("total"))).list();
        var faixas = FAIXAS.stream().map(f -> {
            long n = contagem.getOrDefault(f, 0L);
            double pct = totalPredicoes == 0 ? 0 : Math.round(n * 10000.0 / totalPredicoes) / 100.0;
            return new PorFaixa(f, n, pct);
        }).toList();

        var usuarios = db.sql("SELECT u.email AS email, COUNT(*) AS total FROM predicoes p JOIN usuarios u ON u.id=p.usuario_id "
                + "WHERE 1=1" + filtro + " GROUP BY u.email ORDER BY COUNT(*) DESC, u.email")
            .params(args).query((rs, i) -> new PorUsuario(rs.getString("email"), rs.getLong("total"))).list();

        var porDia = new TreeMap<LocalDate, Long>();
        db.sql("SELECT " + DIA + " AS dia, COUNT(*) AS total FROM predicoes p WHERE 1=1" + filtro
                + " GROUP BY " + DIA + " ORDER BY " + DIA)
            .params(args).query((rs, i) -> porDia.put(rs.getObject("dia", LocalDate.class), rs.getLong("total"))).list();
        return new Painel(new Periodo(inicio, fim), totais[1], totalPredicoes, totais[2], faixas, usuarios,
            serie(porDia, inicio, fim));
    }

    /** Série diária. Dias sem predição entram com zero quando o intervalo tem até 366 dias. */
    private static List<PorDia> serie(TreeMap<LocalDate, Long> porDia, LocalDate inicio, LocalDate fim) {
        if (porDia.isEmpty() && (inicio == null || fim == null)) return List.of();
        var de = inicio != null ? inicio : porDia.firstKey();
        var ate = fim != null ? fim : porDia.lastKey();
        var lista = new ArrayList<PorDia>();
        if (de.until(ate, java.time.temporal.ChronoUnit.DAYS) > MAX_DIAS_PREENCHIDOS) {
            porDia.forEach((d, n) -> lista.add(new PorDia(d, n)));
            return lista;
        }
        for (var d = de; !d.isAfter(ate); d = d.plusDays(1)) lista.add(new PorDia(d, porDia.getOrDefault(d, 0L)));
        return lista;
    }
}
