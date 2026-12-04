package br.edu.srag.util;

import br.edu.srag.excecao.Erros;

import java.time.*;
import java.util.*;
import org.springframework.http.ResponseEntity;

/**
 * Paginação opcional e ordenação segura. Sem page, size nem sort, o comportamento antigo continua:
 * um array com no máximo 500 itens. Com page ou size, a resposta continua sendo um array (a página)
 * e os totais vão nos cabeçalhos X-Total-Count, X-Page e X-Size. A coluna de ordenação só vem de
 * uma lista fixa de campos, nunca do texto recebido. A API não configura CORS (o front é servido
 * pela mesma origem), então não há lista de cabeçalhos expostos a ajustar.
 */
public final class Paginacao {
    private Paginacao() {}
    public static final int TETO_SEM_PAGINA = 500;
    public static final int TAMANHO_PADRAO = 20;
    public static final int TAMANHO_MAXIMO = 200;
    public static final ZoneId ZONA = ZoneId.of("America/Sao_Paulo");

    public record Pedido(boolean paginado, int page, int size, String coluna, boolean desc) {
        public long limite() { return paginado ? size : TETO_SEM_PAGINA; }
        public long deslocamento() { return paginado ? (long) page * size : 0; }
        /** Cláusula ORDER BY montada só com colunas da lista fixa, com desempate estável pelo identificador. */
        public String ordem(String desempate) {
            var sql = " ORDER BY " + coluna + (desc ? " DESC" : " ASC");
            return coluna.equals(desempate) ? sql : sql + ", " + desempate + " DESC";
        }
    }
    public record Pagina<T>(List<T> itens, long total, Pedido pedido) {
        public ResponseEntity<List<T>> resposta() {
            var ok = ResponseEntity.ok();
            if (pedido.paginado())
                ok.header("X-Total-Count", Long.toString(total)).header("X-Page", Integer.toString(pedido.page()))
                  .header("X-Size", Integer.toString(pedido.size()));
            return ok.body(itens);
        }
    }

    /**
     * @param campos campos públicos de ordenação e a coluna SQL de cada um
     * @param padrao campo usado quando sort não é enviado (em ordem decrescente)
     */
    public static Pedido pedido(Integer page, Integer size, String sort, Map<String, String> campos, String padrao) {
        boolean paginado = page != null || size != null;
        int p = page == null ? 0 : page;
        int s = size == null ? TAMANHO_PADRAO : size;
        if (p < 0) throw new Erros.Invalido("O parâmetro 'page' deve ser maior ou igual a zero.");
        if (s < 1 || s > TAMANHO_MAXIMO)
            throw new Erros.Invalido("O parâmetro 'size' deve estar entre 1 e " + TAMANHO_MAXIMO + ".");
        if ((long) p * s > Integer.MAX_VALUE) throw new Erros.Invalido("O parâmetro 'page' é grande demais.");
        String campo = padrao;
        boolean desc = true;
        if (sort != null && !sort.isBlank()) {
            var partes = sort.split(",", -1);
            if (partes.length > 2) throw ordenacaoInvalida(campos);
            campo = partes[0].trim();
            desc = false;
            if (partes.length == 2) {
                var sentido = partes[1].trim().toLowerCase(Locale.ROOT);
                if (!sentido.equals("asc") && !sentido.equals("desc")) throw ordenacaoInvalida(campos);
                desc = sentido.equals("desc");
            }
        }
        var coluna = campos.get(campo);
        if (coluna == null) throw ordenacaoInvalida(campos);
        return new Pedido(paginado, p, s, coluna, desc);
    }
    private static Erros.Invalido ordenacaoInvalida(Map<String, String> campos) {
        return new Erros.Invalido("Ordenação inválida. Use 'campo' ou 'campo,asc|desc' com um destes campos: "
            + String.join(", ", new TreeSet<>(campos.keySet())) + ".");
    }

    public static final LocalDate DATA_MINIMA = LocalDate.of(1900, 1, 1);
    public static final LocalDate DATA_MAXIMA = LocalDate.of(2100, 12, 31);

    public static void conferirPeriodo(LocalDate inicio, LocalDate fim) {
        for (var d : new LocalDate[] {inicio, fim})
            if (d != null && (d.isBefore(DATA_MINIMA) || d.isAfter(DATA_MAXIMA)))
                throw new Erros.Invalido("As datas devem estar entre 1900-01-01 e 2100-12-31.");
        if (inicio != null && fim != null && inicio.isAfter(fim))
            throw new Erros.Invalido("A data final deve ser igual ou posterior à inicial.");
    }
    public static OffsetDateTime inicioDoDia(LocalDate dia) { return dia.atStartOfDay(ZONA).toOffsetDateTime(); }
    public static OffsetDateTime fimExclusivo(LocalDate dia) { return dia.plusDays(1).atStartOfDay(ZONA).toOffsetDateTime(); }
}
