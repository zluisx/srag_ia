package br.edu.srag;

import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Casos de uso de registros e predições. Cada operação que altera dados grava uma linha na
 * trilha de auditoria na mesma transação. Operações que mudam os números do painel gerencial
 * invalidam o cache do painel só depois do commit.
 */
@Service
class Analises {
    private final Registros registros;
    private final Modelo modelo;
    private final Operacoes operacoes;
    private final CacheManager caches;
    Analises(Registros registros, Modelo modelo, Operacoes operacoes, CacheManager caches) {
        this.registros=registros; this.modelo=modelo; this.operacoes=operacoes; this.caches=caches;
    }

    @Transactional
    public Registros.Caso criar(long autor,Modelo.Entrada entrada) {
        modelo.validar(entrada);
        var caso = registros.criar(autor,entrada);
        operacoes.registrar("CASO_CRIAR","CASO",caso.id(),autor,null);
        return caso;
    }
    @Transactional
    public Registros.Caso editar(long id,long autor,Modelo.Entrada entrada) {
        modelo.validar(entrada);
        registros.editar(id,autor,entrada);
        operacoes.registrar("CASO_EDITAR","CASO",id,autor,null);
        return new Registros.Caso(id,entrada);
    }
    @Transactional
    public void arquivar(long id,long autor) {
        registros.excluir(id,autor);
        operacoes.registrar("CASO_ARQUIVAR","CASO",id,autor,"exclusão lógica");
    }
    @Transactional
    public Registros.Predicao executar(long id,long autor) {
        if (registros.arquivado(id,autor))
            throw new Erros.Conflito("O registro está arquivado e não pode gerar nova predição.");
        var caso = registros.caso(id,autor,true);
        var resultado = modelo.avaliar(caso.entrada());
        long predicao = registros.salvarPredicao(caso,autor,resultado);
        operacoes.registrar("PREDICAO_CRIAR","PREDICAO",predicao,autor,
            "caso=" + id + "; faixa=" + resultado.faixa() + "; versao=" + resultado.versao());
        invalidarPainel();
        return registros.predicao(predicao,autor);
    }
    @Transactional
    public void revisar(long id,long autor) {
        registros.revisar(id,autor);
        operacoes.registrar("REVISAO_SOLICITAR","PREDICAO",id,autor,null);
        invalidarPainel();
    }

    private void invalidarPainel() {
        Runnable limpar = () -> { var cache = caches.getCache(Caches.PAINEL); if (cache != null) cache.clear(); };
        if (TransactionSynchronizationManager.isSynchronizationActive())
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() { limpar.run(); }
            });
        else limpar.run();
    }
}
