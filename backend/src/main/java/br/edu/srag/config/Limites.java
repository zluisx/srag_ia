package br.edu.srag.config;

import br.edu.srag.controller.SessaoController;
import br.edu.srag.excecao.Tratamento;

import java.io.IOException;
import java.util.concurrent.ConcurrentHashMap;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

/**
 * Limite geral de requisições para /api/**, em memória e sem biblioteca externa. Usa balde de fichas:
 * cada chave (IP e, depois da autenticação, o usuário) tem capacidade srag.rate.limit e se reabastece
 * de forma contínua ao longo de srag.rate.janela-segundos. Sem ficha, a resposta é 429 com Retry-After
 * e corpo no formato padrão de erro. O limite de tentativas de login por e-mail continua em {@link SessaoController}.
 * <p>
 * Propriedades: srag.rate.limit (padrão 600, 0 desliga), srag.rate.janela-segundos (padrão 60) e
 * srag.rate.confiar-x-forwarded-for (padrão false). O cabeçalho X-Forwarded-For só é lido quando essa
 * última estiver ligada, o que só é seguro atrás de um proxy reverso que o sobrescreva. Nesse caso vale
 * o último endereço da lista, o que o proxy confiável acrescentou, e não o primeiro, que o cliente controla.
 */
@Component
public class Limites {
    private static final int MAX_CHAVES = 100_000;

    private static final class Balde {
        double fichas;
        long ultimo;
        Balde(double fichas, long ultimo) { this.fichas = fichas; this.ultimo = ultimo; }
    }

    private final int limite;
    private final long janelaMs;
    private final boolean confiarProxy;
    private final ObjectMapper json;
    private final ConcurrentHashMap<String, Balde> baldes = new ConcurrentHashMap<>();
    private long chamadas;

    public Limites(@Value("${srag.rate.limit:600}") int limite,
            @Value("${srag.rate.janela-segundos:60}") int janelaSegundos,
            @Value("${srag.rate.confiar-x-forwarded-for:false}") boolean confiarProxy,
            ObjectMapper json) {
        this.limite = limite;
        this.janelaMs = Math.max(1, janelaSegundos) * 1000L;
        this.confiarProxy = confiarProxy;
        this.json = json;
    }

    /** Consome uma ficha da chave. Devolve 0 se liberado, ou os segundos até haver uma ficha. */
    public long consumir(String chave) { return consumir(chave, System.currentTimeMillis()); }

    public long consumir(String chave, long agora) { return consumir(chave, agora, limite); }

    /** Limite mais estrito para uma chave específica (por exemplo, a renovação de token). 0 ou menos desliga. */
    public long consumir(String chave, int capacidade) { return consumir(chave, System.currentTimeMillis(), capacidade); }

    private long consumir(String chave, long agora, int capacidade) {
        if (limite <= 0 || capacidade <= 0) return 0;
        limparSeNecessario(agora);
        var balde = baldes.computeIfAbsent(chave, k -> new Balde(capacidade, agora));
        synchronized (balde) {
            double taxa = (double) capacidade / janelaMs;
            balde.fichas = Math.min(capacidade, balde.fichas + Math.max(0, agora - balde.ultimo) * taxa);
            balde.ultimo = agora;
            if (balde.fichas >= 1) { balde.fichas -= 1; return 0; }
            return Math.max(1, (long) Math.ceil((1 - balde.fichas) / taxa / 1000.0));
        }
    }

    /** A cada 1024 chamadas, descarta baldes ociosos (já cheios de novo) e protege contra crescimento sem fim. */
    private synchronized void limparSeNecessario(long agora) {
        if (++chamadas % 1024 != 0 && baldes.size() < MAX_CHAVES) return;
        baldes.entrySet().removeIf(e -> agora - e.getValue().ultimo > janelaMs);
        if (baldes.size() >= MAX_CHAVES) {
            // Expulsa só os 10% mais antigos. Zerar tudo deixaria quem inunda com chaves novas reiniciar os limites.
            baldes.entrySet().stream()
                .sorted(java.util.Comparator.comparingLong(e -> e.getValue().ultimo))
                .limit(MAX_CHAVES / 10)
                .map(java.util.Map.Entry::getKey)
                .toList()
                .forEach(baldes::remove);
        }
    }

    public String ip(HttpServletRequest req) {
        if (confiarProxy) {
            var cabecalho = req.getHeader("X-Forwarded-For");
            if (cabecalho != null && !cabecalho.isBlank()) {
                var partes = cabecalho.split(",");
                var ultimo = partes[partes.length - 1].trim();
                if (!ultimo.isEmpty() && ultimo.length() <= 45) return ultimo;
            }
        }
        return req.getRemoteAddr();
    }

    private void recusar(HttpServletRequest req, HttpServletResponse res, long segundos) throws IOException {
        var corpo = Tratamento.problema(HttpStatus.TOO_MANY_REQUESTS,
            "Limite de requisições excedido. Tente novamente em " + segundos + " segundos.", req.getRequestURI());
        res.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        res.setHeader("Retry-After", Long.toString(segundos));
        res.setContentType("application/problem+json");
        res.setCharacterEncoding("UTF-8");
        res.getWriter().write(json.writeValueAsString(corpo));
    }

    private abstract class Filtro extends OncePerRequestFilter {
        @Override protected boolean shouldNotFilter(HttpServletRequest req) { return !req.getRequestURI().startsWith("/api/"); }
        abstract String chave(HttpServletRequest req);
        @Override protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain cadeia)
                throws ServletException, IOException {
            var chave = chave(req);
            long espera = chave == null ? 0 : consumir(chave);
            if (espera > 0) recusar(req, res, espera);
            else cadeia.doFilter(req, res);
        }
    }

    /** Roda antes do Spring Security: protege inclusive o login e as chamadas com token inválido. */
    @Bean FilterRegistrationBean<OncePerRequestFilter> limiteGeralPorIp() {
        var registro = new FilterRegistrationBean<OncePerRequestFilter>(new Filtro() {
            @Override String chave(HttpServletRequest req) { return "ip:" + ip(req); }
        });
        registro.addUrlPatterns("/api/*");
        registro.setOrder(Ordered.HIGHEST_PRECEDENCE + 100);
        return registro;
    }

    /** Entra na cadeia do Spring Security depois da leitura do token, para limitar por usuário autenticado. */
    public OncePerRequestFilter porUsuario() {
        return new Filtro() {
            @Override String chave(HttpServletRequest req) {
                Authentication a = SecurityContextHolder.getContext().getAuthentication();
                return a instanceof JwtAuthenticationToken t && t.isAuthenticated() ? "usuario:" + t.getName() : null;
            }
        };
    }
}
