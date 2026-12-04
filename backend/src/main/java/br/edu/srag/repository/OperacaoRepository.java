package br.edu.srag.repository;

import br.edu.srag.entidade.OperacaoEntity;
import br.edu.srag.entidade.UsuarioEntity;
import br.edu.srag.modelo.FiltroOperacoes;
import br.edu.srag.modelo.Operacao;
import br.edu.srag.util.Paginacao;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.TypedQuery;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Trilha de auditoria das operações (criar, editar, arquivar, prever, revisar, gerir usuários,
 * entrar e exportar). Só insere e consulta. O detalhe é curto e livre de segredos e de dados clínicos.
 */
@Repository
public class OperacaoRepository {
    public static final Map<String, String> CAMPOS = Map.of("id", "o.id", "instante", "o.instante",
        "acao", "o.acao", "entidade", "o.entidade");
    private static final int MAX_DETALHE = 300;

    @PersistenceContext
    private EntityManager em;
    private final OperacaoJpaRepository jpa;
    public OperacaoRepository(OperacaoJpaRepository jpa) { this.jpa = jpa; }

    /** Grava uma linha. O detalhe é cortado em 300 caracteres e quebras de linha viram espaço. */
    @Transactional
    public void registrar(String acao, String entidade, Long entidadeId, Long usuarioId, String detalhe) {
        String d = detalhe == null ? null : detalhe.replaceAll("[\\r\\n\\t]+", " ").trim();
        if (d != null && d.length() > MAX_DETALHE) d = d.substring(0, MAX_DETALHE);
        var usuario = usuarioId == null ? null : em.getReference(UsuarioEntity.class, usuarioId);
        jpa.saveAndFlush(new OperacaoEntity(acao, entidade, entidadeId, usuario, d));
    }

    private static Operacao paraOperacao(OperacaoEntity o) {
        return new Operacao(o.getId(), o.getAcao(), o.getEntidade(), o.getEntidadeId(),
            o.getUsuario() == null ? null : o.getUsuario().getEmail(), o.getInstante(), o.getDetalhe());
    }

    @Transactional(readOnly = true)
    public Paginacao.Pagina<Operacao> listar(FiltroOperacoes f, Paginacao.Pedido pedido) {
        var onde = new StringBuilder();
        var params = new HashMap<String, Object>();
        if (f.acao() != null) { onde.append(" and o.acao = :acao"); params.put("acao", f.acao()); }
        if (f.entidade() != null) { onde.append(" and o.entidade = :entidade"); params.put("entidade", f.entidade()); }
        if (f.email() != null) { onde.append(" and u.email = :email"); params.put("email", f.email().trim().toLowerCase(Locale.ROOT)); }
        if (f.inicio() != null) { onde.append(" and o.instante >= :inicio"); params.put("inicio", Paginacao.inicioDoDia(f.inicio())); }
        if (f.fim() != null) { onde.append(" and o.instante < :fim"); params.put("fim", Paginacao.fimExclusivo(f.fim())); }
        var itens = com(em.createQuery("select o from OperacaoEntity o left join fetch o.usuario u where 1=1" + onde
                + pedido.ordem("o.id"), OperacaoEntity.class), params)
            .setFirstResult((int) pedido.deslocamento()).setMaxResults((int) pedido.limite())
            .getResultList().stream().map(OperacaoRepository::paraOperacao).toList();
        long total = pedido.paginado()
            ? com(em.createQuery("select count(o) from OperacaoEntity o left join o.usuario u where 1=1" + onde, Long.class), params)
                .getSingleResult()
            : itens.size();
        return new Paginacao.Pagina<>(itens, total, pedido);
    }

    private static <T> TypedQuery<T> com(TypedQuery<T> q, Map<String, Object> params) {
        params.forEach(q::setParameter);
        return q;
    }
}
