package br.edu.srag.service;

import br.edu.srag.config.Caches;
import br.edu.srag.excecao.Erros;
import br.edu.srag.repository.CasoRepository;
import br.edu.srag.repository.OperacaoRepository;
import br.edu.srag.util.Paginacao;

import java.util.ArrayList;
import java.util.List;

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
public class AnaliseService {
    private final CasoRepository registros;
    private final ModeloService modelo;
    private final OperacaoRepository operacoes;
    private final CacheManager caches;
    public AnaliseService(CasoRepository registros, ModeloService modelo, OperacaoRepository operacoes, CacheManager caches) {
        this.registros=registros; this.modelo=modelo; this.operacoes=operacoes; this.caches=caches;
    }

    @Transactional
    public CasoRepository.Caso criar(long autor,ModeloService.Entrada entrada) {
        modelo.validar(entrada);
        var caso = registros.criar(autor,entrada);
        operacoes.registrar("CASO_CRIAR","CASO",caso.id(),autor,null);
        return caso;
    }
    @Transactional
    public CasoRepository.Caso editar(long id,long autor,ModeloService.Entrada entrada) {
        modelo.validar(entrada);
        registros.editar(id,autor,entrada);
        operacoes.registrar("CASO_EDITAR","CASO",id,autor,null);
        return new CasoRepository.Caso(id,entrada);
    }
    @Transactional
    public void arquivar(long id,long autor) {
        registros.excluir(id,autor);
        operacoes.registrar("CASO_ARQUIVAR","CASO",id,autor,"exclusão lógica");
    }
    @Transactional
    public CasoRepository.Predicao executar(long id,long autor) {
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

    public CasoRepository.Caso caso(long id, long autor) { return registros.caso(id, autor, false); }
    public Paginacao.Pagina<CasoRepository.Caso> casos(long autor, Paginacao.Pedido pedido) { return registros.casos(autor, pedido); }
    public Paginacao.Pagina<CasoRepository.Predicao> historico(CasoRepository.Filtro filtro, Paginacao.Pedido pedido) {
        return registros.historico(filtro, pedido);
    }

    /** Exporta a auditoria e registra a exportação na trilha, sem guardar dados clínicos. */
    @Transactional
    public List<CasoRepository.Predicao> exportarAuditoria(CasoRepository.Filtro filtro, long autor) {
        var linhas = registros.exportar(filtro);
        var usados = new ArrayList<String>();
        if (filtro.email() != null) usados.add("usuário");
        if (filtro.faixa() != null) usados.add("faixa");
        if (filtro.inicio() != null) usados.add("início");
        if (filtro.fim() != null) usados.add("fim");
        operacoes.registrar("AUDITORIA_EXPORTAR", "AUDITORIA", null, autor,
            "linhas=" + linhas.size() + "; filtros=" + (usados.isEmpty() ? "nenhum" : String.join(",", usados)));
        return linhas;
    }

    public Paginacao.Pagina<OperacaoRepository.Operacao> trilha(OperacaoRepository.Filtro filtro, Paginacao.Pedido pedido) {
        return operacoes.listar(filtro, pedido);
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
