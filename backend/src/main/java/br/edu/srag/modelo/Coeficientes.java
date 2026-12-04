package br.edu.srag.modelo;

import java.util.*;
public record Coeficientes(double intercepto, Map<String, Map<String, Double>> pesos) {}
