package br.edu.srag.modelo;

import br.edu.srag.excecao.Erros;
import br.edu.srag.util.Paginacao;
import java.time.*;
import java.util.*;
/** Filtros do histórico. dono limita às predições do próprio usuário; os demais são opcionais. */
public record FiltroPredicoes(Long dono, Long caso, String email, String faixa, LocalDate inicio, LocalDate fim) {
    public FiltroPredicoes {
        Paginacao.conferirPeriodo(inicio, fim);
        if (faixa != null && !List.of("Baixo","Médio","Alto").contains(faixa))
            throw new Erros.Invalido("Faixa de risco inválida.");
    }
}
