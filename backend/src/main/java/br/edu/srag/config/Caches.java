package br.edu.srag.config;

import br.edu.srag.service.AnaliseService;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.concurrent.ConcurrentMapCache;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Cache em memória do Spring (sem biblioteca externa). O que entra e o que não entra:
 * <ul>
 *   <li>{@value #MODELO}: metadados do modelo (versão, limiares, métricas). São dados públicos,
 *       lidos do classpath e imutáveis até um novo deploy, que reinicia o processo.</li>
 *   <li>{@value #PAINEL}: agregados do painel gerencial (contagens por faixa, por usuário e por dia).
 *       Não identificam nenhuma pessoa atendida. Mudam só quando surge uma predição ou um pedido de
 *       revisão, e nesses momentos o cache é esvaziado depois do commit ({@link AnaliseService}).</li>
 *   <li>Nunca é cacheado: casos, predições individuais, usuários, auditoria e exportação. São dados
 *       individuais, filtrados por perfil, e uma resposta guardada poderia vazar entre usuários.</li>
 * </ul>
 * Cada cache guarda no máximo {@value #LIMITE} entradas e se esvazia ao atingi-lo, para que
 * consultas com muitos períodos diferentes não cresçam a memória sem limite.
 */
@Configuration
@EnableCaching
public class Caches {
    public static final String MODELO = "modelo";
    public static final String PAINEL = "painel";
    public static final int LIMITE = 100;

    /**
     * Geração do painel, parte da chave do cache. Cada invalidação a incrementa: um cálculo que começou
     * antes do commit de uma predição grava o resultado numa geração antiga, que ninguém mais lê.
     */
    private static final java.util.concurrent.atomic.AtomicLong GERACAO_PAINEL = new java.util.concurrent.atomic.AtomicLong();
    public static long geracaoPainel() { return GERACAO_PAINEL.get(); }
    public static void novaGeracaoPainel() { GERACAO_PAINEL.incrementAndGet(); }

    /** Mapa com teto de tamanho: ao encher, esvazia antes de gravar. */
    public static final class Limitado extends ConcurrentHashMap<Object, Object> {
        private void abrirEspaco() { if (size() >= LIMITE) clear(); }
        @Override public Object put(Object chave, Object valor) { abrirEspaco(); return super.put(chave, valor); }
        @Override public Object putIfAbsent(Object chave, Object valor) { abrirEspaco(); return super.putIfAbsent(chave, valor); }
        @Override public Object computeIfAbsent(Object chave, java.util.function.Function<? super Object, ?> f) {
            if (!containsKey(chave)) abrirEspaco();
            return super.computeIfAbsent(chave, f);
        }
    }

    @Bean CacheManager cacheManager() {
        var gerente = new ConcurrentMapCacheManager() {
            @Override protected org.springframework.cache.Cache createConcurrentMapCache(String nome) {
                return new ConcurrentMapCache(nome, new Limitado(), isAllowNullValues());
            }
        };
        gerente.setCacheNames(List.of(MODELO, PAINEL));
        return gerente;
    }
}
