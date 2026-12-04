package br.edu.srag.service;

import br.edu.srag.excecao.Erros;
import br.edu.srag.util.Regressao;

import java.io.IOException;
import java.util.*;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.annotations.media.Schema;

@Service
public class ModeloService {
    private static final List<String> CODIGOS = List.of("1", "2", "9");
    public record Entrada(@Schema(description="Índice da faixa etária, de 0 a 6", example="4") Integer idade,
                   @Schema(description="Seis sinais. Use 1 para sim, 2 para não ou 9 para ignorado. Ao menos um deve ser 1 ou 2.",
                     example="{\"DISPNEIA\":\"1\",\"DESC_RESP\":\"1\",\"SATURACAO\":\"2\",\"FEBRE\":\"1\",\"TOSSE\":\"1\",\"FADIGA\":\"9\"}")
                   Map<String,String> sinais,
                   @Schema(description="Doze comorbidades. Use 1 para sim, 2 para não ou 9 para ignorado. Só \"sim\" aumenta a estimativa.",
                     example="{\"PUERPERA\":\"2\",\"CARDIOPATI\":\"1\",\"HEMATOLOGI\":\"2\",\"SIND_DOWN\":\"2\",\"HEPATICA\":\"2\",\"ASMA\":\"2\",\"DIABETES\":\"1\",\"NEUROLOGIC\":\"2\",\"PNEUMOPATI\":\"2\",\"IMUNODEPRE\":\"2\",\"RENAL\":\"2\",\"OBESIDADE\":\"9\"}")
                   Map<String,String> comorbidades) {}
    public record Fator(String campo, String referencia, double diferenca) {}
    public record Resultado(double probabilidade, boolean alerta, String faixa, String versao, List<Fator> fatores) {}
    public record Coeficientes(double intercepto, Map<String, Map<String, Double>> pesos) {}
    private static final int MAX_FATORES = 5;
    public final JsonNode meta;
    private final Regressao regressao;
    private final List<String> ordem;
    private final List<String> ordemComorbidades;
    private final Map<String, String> referencia = new LinkedHashMap<>();

    public ModeloService(ObjectMapper json) throws IOException {
        try (var metadados = new ClassPathResource("modelo/metadados.json").getInputStream();
             var coeficientes = new ClassPathResource("modelo/coeficientes.json").getInputStream()) {
            meta = json.readTree(metadados);
            var c = json.readValue(coeficientes, Coeficientes.class);
            regressao = new Regressao(c.intercepto(), c.pesos());
        }
        ordem = meta.get("ordem").values().stream().map(n -> n.asString()).toList();
        ordemComorbidades = meta.get("ordem_comorbidades").values().stream().map(n -> n.asString()).toList();
        var ref = meta.get("referencia");
        referencia.put("idade", ref.get("idade").asString());
        ordem.forEach(c -> referencia.put(c, ref.get(c).asString()));
        ordemComorbidades.forEach(c -> referencia.put(c, ref.get(c).asString()));
    }
    public void validar(Entrada e) {
        if (e == null || e.idade() == null || e.idade() < 0 || e.idade() >= meta.get("idades").size())
            throw invalido("Escolha uma faixa etária válida.");
        if (e.sinais() == null || !e.sinais().keySet().equals(Set.copyOf(ordem)))
            throw invalido("Informe exatamente os seis sinais da ficha.");
        if (e.comorbidades() == null || !e.comorbidades().keySet().equals(Set.copyOf(ordemComorbidades)))
            throw invalido("Informe as doze comorbidades da ficha. Use 9 para ignorado.");
        if (codigoInvalido(e.sinais()) || codigoInvalido(e.comorbidades()))
            throw invalido("Os códigos permitidos são 1, 2 e 9.");
        if (e.sinais().values().stream().allMatch("9"::equals))
            throw invalido("Informe pelo menos um sinal conhecido.");
    }
    private Erros.Invalido invalido(String mensagem) { return new Erros.Invalido(mensagem); }
    private static boolean codigoInvalido(Map<String, String> campos) {
        return campos.values().stream().anyMatch(v -> v == null || !CODIGOS.contains(v));
    }
    private Map<String, String> valores(Entrada e) {
        var valores = new LinkedHashMap<String, String>();
        valores.put("idade", e.idade().toString());
        ordem.forEach(c -> valores.put(c, e.sinais().get(c)));
        // Só "sim" conta como comorbidade. "Não" e "ignorado" têm o mesmo efeito, como no treino (scripts/atributos.py).
        ordemComorbidades.forEach(c -> valores.put(c, "1".equals(e.comorbidades().get(c)) ? "1" : "2"));
        return valores;
    }
    public Resultado avaliar(Entrada e) {
        validar(e);
        var valores = valores(e);
        double p = regressao.probabilidade(valores);
        var fatores = new ArrayList<Fator>();
        for (var campo : valores.keySet()) {
            var alternativa = new LinkedHashMap<>(valores);
            alternativa.put(campo, referencia.get(campo));
            double delta = p - regressao.probabilidade(alternativa);
            if (Math.abs(delta) > 1e-12) fatores.add(new Fator(campo, referencia.get(campo), delta));
        }
        fatores.sort(Comparator.comparingDouble((Fator f) -> Math.abs(f.diferenca())).reversed());
        boolean alerta = p >= meta.get("limiar").asDouble();
        String faixa = p >= meta.get("alto").asDouble() ? "Alto" : alerta ? "Médio" : "Baixo";
        return new Resultado(p, alerta, faixa, meta.get("versao").asString(), fatores.stream().limit(MAX_FATORES).toList());
    }
}
