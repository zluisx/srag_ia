package br.edu.srag.modelo;

import java.time.*;
import java.util.*;
public record Predicao(long id, long caso, String usuario, OffsetDateTime instante, Entrada entrada,
                Resultado resultado, boolean revisao) {}
