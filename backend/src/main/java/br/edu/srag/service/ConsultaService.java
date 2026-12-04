package br.edu.srag.service;

import br.edu.srag.config.Caches;
import br.edu.srag.repository.PainelRepository;
import br.edu.srag.util.Paginacao;

import java.time.LocalDate;
import java.util.*;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;

/**
 * Consultas frequentes que podem ser guardadas em cache. Veja {@link Caches} para o motivo de cada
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

    private final PainelRepository painelRepo;
    private final ModeloService modelo;
    public ConsultaService(PainelRepository painelRepo, ModeloService modelo) { this.painelRepo = painelRepo; this.modelo = modelo; }

    /** Metadados públicos do modelo. A chave é fixa porque o conteúdo só muda com novo deploy. */
    @Cacheable(Caches.MODELO)
    public JsonNode modelo() { return modelo.meta; }

    /**
     * Painel gerencial. Só agregados em SQL (GROUP BY), sem dados de pessoas atendidas. O cache é
     * esvaziado quando surge uma predição ou um pedido de revisão. A chave inclui o período.
     */
    @Cacheable(value = Caches.PAINEL, key = "#inicio + '|' + #fim + '|' + T(br.edu.srag.config.Caches).geracaoPainel()")
    @Transactional(readOnly = true)
    public Painel painel(LocalDate inicio, LocalDate fim) {
        Paginacao.conferirPeriodo(inicio, fim);
        var totais = painelRepo.totais(inicio, fim);
        long totalPredicoes = totais.predicoes();
        var contagem = painelRepo.contagemPorFaixa(inicio, fim);
        var faixas = FAIXAS.stream().map(f -> {
            long n = contagem.getOrDefault(f, 0L);
            double pct = totalPredicoes == 0 ? 0 : Math.round(n * 10000.0 / totalPredicoes) / 100.0;
            return new PorFaixa(f, n, pct);
        }).toList();
        var usuarios = painelRepo.analisesPorUsuario(inicio, fim).stream()
            .map(u -> new PorUsuario(u.email(), u.total())).toList();
        return new Painel(new Periodo(inicio, fim), totais.casos(), totalPredicoes, totais.revisoes(), faixas, usuarios,
            serie(painelRepo.contagemPorDia(inicio, fim), inicio, fim));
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
