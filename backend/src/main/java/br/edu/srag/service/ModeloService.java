package br.edu.srag.service;

import br.edu.srag.modelo.Coeficientes;
import br.edu.srag.modelo.Entrada;
import br.edu.srag.modelo.Fator;
import br.edu.srag.modelo.Resultado;

import br.edu.srag.excecao.Erros;
import br.edu.srag.util.Regressao;

import java.io.IOException;
import java.util.*;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
public class ModeloService {
    private static final List<String> CODIGOS = List.of("1", "2", "9");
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
