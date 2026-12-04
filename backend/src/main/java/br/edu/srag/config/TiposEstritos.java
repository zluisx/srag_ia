package br.edu.srag.config;



import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.cfg.CoercionAction;
import tools.jackson.databind.cfg.CoercionInputShape;
import tools.jackson.databind.type.LogicalType;

/**
 * Validação de tipos na entrada da API. Por padrão o Jackson converte em silêncio: o texto "4" vira o número 4
 * e o número 1 vira o texto "1". Aqui a conversão de número, decimal e booleano para texto é recusada (400).
 * A conversão de texto para número é recusada pela propriedade
 * spring.jackson.mapper.allow-coercion-of-scalars=false, em application.properties.
 * Assim "idade": "4", "FEBRE": 1 e "senha": 123456 não passam pelas regras de qualidade por engano.
 */
@Configuration
public class TiposEstritos {
    @Bean JsonMapperBuilderCustomizer tiposEstritosNaEntrada() {
        return construtor -> construtor.withCoercionConfig(LogicalType.Textual, regra -> {
            regra.setCoercion(CoercionInputShape.Integer, CoercionAction.Fail);
            regra.setCoercion(CoercionInputShape.Float, CoercionAction.Fail);
            regra.setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail);
        });
    }
}
