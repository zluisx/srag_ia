package br.edu.srag;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

class ModeloTest {
    static final List<String> SINAIS = List.of("DISPNEIA", "DESC_RESP", "SATURACAO", "FEBRE", "TOSSE", "FADIGA");
    static final List<String> COMORBIDADES = List.of("PUERPERA", "CARDIOPATI", "HEMATOLOGI", "SIND_DOWN", "HEPATICA",
        "ASMA", "DIABETES", "NEUROLOGIC", "PNEUMOPATI", "IMUNODEPRE", "RENAL", "OBESIDADE");
    final Modelo modelo = criar();

    static Modelo criar() {
        try { return new Modelo(new ObjectMapper()); } catch (Exception e) { throw new IllegalStateException(e); }
    }
    /** Monta um mapa a partir de uma sequência de códigos, na ordem dos campos. */
    static Map<String, String> mapa(List<String> campos, String codigos) {
        var m = new LinkedHashMap<String, String>();
        for (int i = 0; i < campos.size(); i++) m.put(campos.get(i), String.valueOf(codigos.charAt(i)));
        return m;
    }
    static Modelo.Entrada ficha(Integer idade, String sinais, String comorbidades) {
        return new Modelo.Entrada(idade, mapa(SINAIS, sinais), mapa(COMORBIDADES, comorbidades));
    }

    /** Probabilidades calculadas pelo Pipeline do scikit-learn (modelo/pipeline.joblib) para as mesmas fichas. */
    static final Object[][] REFERENCIA_PYTHON = {
        {5, "999119", "999999999999", 0.04433987309190737},
        {1, "112111", "999999999999", 0.17250820161091068},
        {5, "111111", "919999999999", 0.3306028530601486},
        {4, "111221", "219999199991", 0.794909123321896}
    };

    @Test void reproduzProbabilidadesDoPipelinePython() {
        for (var caso : REFERENCIA_PYTHON) {
            var r = modelo.avaliar(ficha((Integer) caso[0], (String) caso[1], (String) caso[2]));
            assertEquals((Double) caso[3], r.probabilidade(), 1e-9, "ficha " + caso[1] + "/" + caso[2]);
        }
    }

    @Test void naoEIgnoradoTemOMesmoEfeitoParaComorbidades() {
        var nao = modelo.avaliar(ficha(4, "112129", "222222222222"));
        var ignorado = modelo.avaliar(ficha(4, "112129", "999999999999"));
        assertEquals(nao.probabilidade(), ignorado.probabilidade(), 1e-12);
        assertTrue(modelo.avaliar(ficha(4, "112129", "212222222222")).probabilidade() > nao.probabilidade(),
            "marcar cardiopatia deve aumentar a estimativa");
    }

    @Test void faixaSegueOsLimiaresDosMetadados() {
        var r = modelo.avaliar(ficha(4, "112129", "212222222222"));
        double limiar = modelo.meta.get("limiar").asDouble(), alto = modelo.meta.get("alto").asDouble();
        assertEquals(r.probabilidade() >= alto ? "Alto" : r.probabilidade() >= limiar ? "Médio" : "Baixo", r.faixa());
        assertEquals(r.probabilidade() >= limiar, r.alerta());
        assertTrue(r.probabilidade() > 0 && r.probabilidade() < 1);
        assertTrue(r.fatores().size() <= 5);
        assertFalse(r.versao().isBlank());
    }

    @Test void rejeitaEntradasInvalidas() {
        var ok = "112129";
        var tudoNao = "222222222222";
        assertThrows(ResponseStatusException.class, () -> modelo.validar(null));
        assertThrows(ResponseStatusException.class, () -> modelo.validar(ficha(null, ok, tudoNao)));
        assertThrows(ResponseStatusException.class, () -> modelo.validar(ficha(-1, ok, tudoNao)));
        assertThrows(ResponseStatusException.class, () -> modelo.validar(ficha(99, ok, tudoNao)));
        assertThrows(ResponseStatusException.class, () -> modelo.validar(ficha(4, "312129", tudoNao)));
        assertThrows(ResponseStatusException.class, () -> modelo.validar(ficha(4, ok, "322222222222")));
        assertThrows(ResponseStatusException.class, () -> modelo.validar(ficha(4, "999999", tudoNao)));
        assertThrows(ResponseStatusException.class, () -> modelo.validar(new Modelo.Entrada(4, mapa(SINAIS, ok), null)));
        assertThrows(ResponseStatusException.class, () -> modelo.validar(new Modelo.Entrada(4, Map.of("DISPNEIA", "1"), mapa(COMORBIDADES, tudoNao))));
        assertThrows(ResponseStatusException.class, () -> modelo.validar(new Modelo.Entrada(4, mapa(SINAIS, ok), Map.of("ASMA", "1"))));
    }
}
