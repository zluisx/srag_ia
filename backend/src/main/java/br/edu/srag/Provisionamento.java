package br.edu.srag;

import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

/** Cria as contas iniciais na partida da aplicação, a partir das variáveis de ambiente SRAG_*. */
@Configuration
class Provisionamento {
    @Bean ApplicationRunner provisionarContas(SessaoService sessao, Environment env) {
        return args -> sessao.provisionar(env);
    }
}
