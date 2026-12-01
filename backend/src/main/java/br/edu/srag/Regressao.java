package br.edu.srag;

import java.util.Map;

/**
 * Regressão logística exportada do scikit-learn: probabilidade = 1 / (1 + e^-z), com
 * z = intercepto + soma do peso de cada atributo na categoria informada.
 * O peso de uma categoria ausente é 0, como o OneHotEncoder(handle_unknown="ignore") do treino.
 */
final class Regressao {
    private final double intercepto;
    private final Map<String, Map<String, Double>> pesos;

    Regressao(double intercepto, Map<String, Map<String, Double>> pesos) {
        this.intercepto = intercepto;
        this.pesos = pesos;
    }

    /** @param valores categoria escolhida para cada atributo (idade, sinais e comorbidades) */
    double probabilidade(Map<String, String> valores) {
        double z = intercepto;
        for (var campo : valores.entrySet()) z += peso(campo.getKey(), campo.getValue());
        return 1.0 / (1.0 + Math.exp(-z));
    }

    private double peso(String campo, String categoria) {
        var categorias = pesos.get(campo);
        if (categorias == null) throw new IllegalArgumentException("Atributo desconhecido: " + campo);
        return categorias.getOrDefault(categoria, 0.0);
    }
}
