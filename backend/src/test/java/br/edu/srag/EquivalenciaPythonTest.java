package br.edu.srag;

import br.edu.srag.modelo.Entrada;

import br.edu.srag.service.ModeloService;

import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Prova permanente de que a inferência do Java dá a mesma probabilidade que o pipeline do scikit-learn.
 * A referência (equivalencia.json) é gerada por scripts/gerar_equivalencia.py a partir de modelo/pipeline.joblib
 * e traz extremos e fichas sorteadas, com comorbidades "9" incluídas (o Java as trata como "não", como o treino).
 * Se o modelo for retreinado sem regerar o arquivo, o teste falha pela versão.
 */
class EquivalenciaPythonTest {
    static final double TOLERANCIA = 1e-9;
    final ObjectMapper json = new ObjectMapper();
    final ModeloService modelo = ModeloTest.criar();

    JsonNode referencia() throws Exception {
        try (var entrada = new ClassPathResource("equivalencia.json").getInputStream()) { return json.readTree(entrada); }
    }
    static Map<String, String> mapa(JsonNode no) {
        var m = new java.util.LinkedHashMap<String, String>();
        no.properties().forEach(e -> m.put(e.getKey(), e.getValue().asString()));
        return m;
    }

    @Test void javaReproduzOPipelinePythonEmMaisDeQuinhentasFichas() throws Exception {
        var ref = referencia();
        assertEquals(modelo.meta.get("versao").asString(), ref.get("versao").asString(),
            "equivalencia.json é de outra versão do modelo: rode python -m scripts.gerar_equivalencia");
        var fichas = ref.get("fichas");
        assertTrue(fichas.size() >= 500, "esperado ao menos 500 fichas, veio " + fichas.size());
        double maior = 0;
        for (JsonNode f : fichas) {
            var entrada = new Entrada(f.get("idade").asInt(), mapa(f.get("sinais")), mapa(f.get("comorbidades")));
            double esperado = f.get("probabilidade").asDouble();
            double obtido = modelo.avaliar(entrada).probabilidade();
            maior = Math.max(maior, Math.abs(esperado - obtido));
            assertEquals(esperado, obtido, TOLERANCIA, "ficha " + f);
        }
        System.out.printf("Equivalência Python x Java: %d fichas, diferença máxima %.3e%n", fichas.size(), maior);
    }

    @Test void referenciaCobreOsExtremosDeIdadeSinaisEComorbidades() throws Exception {
        var idades = new java.util.TreeSet<Integer>();
        boolean todasSim = false, todasNao = false, todasIgnoradas = false, noveMisturado = false;
        for (JsonNode f : referencia().get("fichas")) {
            idades.add(f.get("idade").asInt());
            var c = mapa(f.get("comorbidades")).values();
            todasSim |= c.stream().allMatch("1"::equals);
            todasNao |= c.stream().allMatch("2"::equals);
            todasIgnoradas |= c.stream().allMatch("9"::equals);
            noveMisturado |= c.contains("9") && c.contains("1");
        }
        assertEquals(java.util.Set.of(0, 1, 2, 3, 4, 5, 6), idades);
        assertTrue(todasSim && todasNao && todasIgnoradas && noveMisturado, "faltam extremos de comorbidades");
    }
}
