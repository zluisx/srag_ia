package br.edu.srag.modelo;

import java.util.*;
public record Resultado(double probabilidade, boolean alerta, String faixa, String versao, List<Fator> fatores) {}
