package br.edu.srag.modelo;

import java.time.*;
import java.util.*;
public record Operacao(long id, String acao, String entidade, Long entidadeId, String usuario,
                OffsetDateTime instante, String detalhe) {}
