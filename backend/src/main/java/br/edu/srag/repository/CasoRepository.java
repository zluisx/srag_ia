package br.edu.srag.repository;

import br.edu.srag.entidade.CasoEntity;
import br.edu.srag.entidade.PredicaoEntity;
import br.edu.srag.entidade.UsuarioEntity;
import br.edu.srag.excecao.Erros;
import br.edu.srag.modelo.Caso;
import br.edu.srag.modelo.Entrada;
import br.edu.srag.modelo.FiltroPredicoes;
import br.edu.srag.modelo.Predicao;
import br.edu.srag.modelo.Resultado;
import br.edu.srag.util.Paginacao;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.TypedQuery;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/**
 * Casos e predições pelo JPA. Os repositórios Spring Data cuidam do básico e as consultas com filtro e
 * paginação usam JPQL, com a ordenação montada só a partir de uma lista fixa de campos (nunca do texto
 * do cliente), e com todos os valores como parâmetros nomeados.
 */
@Repository
public class CasoRepository {
    public static final Map<String, String> CAMPOS_CASO = Map.of("id", "c.id");
    public static final Map<String, String> CAMPOS_PREDICAO =
        Map.of("id", "p.id", "instante", "p.instante", "faixa", "p.faixa", "caso", "p.caso.id");
    public static final int TETO_EXPORTACAO = 10_000;

    private static final String PREDICOES = "from PredicaoEntity p join fetch p.usuario u join fetch p.caso c where 1=1";

    @PersistenceContext
    private EntityManager em;
    private final CasoJpaRepository casos;
    private final PredicaoJpaRepository predicoes;
    private final ObjectMapper json;

    public CasoRepository(CasoJpaRepository casos, PredicaoJpaRepository predicoes, ObjectMapper json) {
        this.casos = casos; this.predicoes = predicoes; this.json = json;
    }

    private Caso paraCaso(CasoEntity c) { return new Caso(c.getId(), json.readValue(c.getEntrada(), Entrada.class)); }

    private Predicao paraPredicao(PredicaoEntity p) {
        return new Predicao(p.getId(), p.getCaso().getId(), p.getUsuario().getEmail(), p.getInstante(),
            json.readValue(p.getEntrada(), Entrada.class), json.readValue(p.getResultado(), Resultado.class), p.isRevisao());
    }

    @Transactional
    public Caso criar(long usuario, Entrada entrada) {
        var salvo = casos.saveAndFlush(new CasoEntity(em.getReference(UsuarioEntity.class, usuario), json.writeValueAsString(entrada)));
        return new Caso(salvo.getId(), entrada);
    }

    @Transactional(readOnly = true)
    public Paginacao.Pagina<Caso> casos(long usuario, Paginacao.Pedido pedido) {
        var itens = em.createQuery("select c from CasoEntity c where c.usuario.id = :usuario and c.excluido = false"
                + pedido.ordem("c.id"), CasoEntity.class)
            .setParameter("usuario", usuario).setFirstResult((int) pedido.deslocamento()).setMaxResults((int) pedido.limite())
            .getResultList().stream().map(this::paraCaso).toList();
        long total = pedido.paginado()
            ? em.createQuery("select count(c) from CasoEntity c where c.usuario.id = :usuario and c.excluido = false", Long.class)
                .setParameter("usuario", usuario).getSingleResult()
            : itens.size();
        return new Paginacao.Pagina<>(itens, total, pedido);
    }

    @Transactional
    public Caso caso(long id, long usuario, boolean bloquear) {
        var achado = bloquear ? casos.ativoDoUsuarioComBloqueio(id, usuario) : casos.ativoDoUsuario(id, usuario);
        return paraCaso(achado.orElseThrow(CasoRepository::ausente));
    }

    /** Indica se o registro é do solicitante e já foi arquivado (exclusão lógica). */
    @Transactional(readOnly = true)
    public boolean arquivado(long id, long usuario) { return casos.arquivadoDoUsuario(id, usuario); }

    @Transactional
    public void editar(long id, long usuario, Entrada entrada) {
        // Com trava: edição e arquivamento simultâneos do mesmo caso não se sobrescrevem (o segundo recebe 409).
        var caso = casos.ativoDoUsuarioComBloqueio(id, usuario);
        if (caso.isEmpty()) throw semAlteracao(id, usuario, "editado");
        caso.get().setEntrada(json.writeValueAsString(entrada));
    }

    @Transactional
    public void excluir(long id, long usuario) {
        var caso = casos.ativoDoUsuarioComBloqueio(id, usuario);
        if (caso.isEmpty()) throw semAlteracao(id, usuario, "arquivado de novo");
        caso.get().arquivar(usuario);
    }

    @Transactional
    public long salvarPredicao(Caso caso, long usuario, Resultado resultado) {
        var p = new PredicaoEntity(em.getReference(CasoEntity.class, caso.id()), em.getReference(UsuarioEntity.class, usuario),
            json.writeValueAsString(caso.entrada()), json.writeValueAsString(resultado), resultado.faixa(), resultado.versao());
        return predicoes.saveAndFlush(p).getId();
    }

    @Transactional(readOnly = true)
    public Predicao predicao(long id, long usuario) {
        return paraPredicao(predicoes.doUsuario(id, usuario).orElseThrow(CasoRepository::ausente));
    }

    /** Condições e parâmetros nomeados do filtro de histórico. */
    private record Onde(String jpql, Map<String, Object> params) {}
    private static Onde onde(FiltroPredicoes f) {
        var sql = new StringBuilder();
        var params = new HashMap<String, Object>();
        if (f.dono() != null) { sql.append(" and u.id = :dono"); params.put("dono", f.dono()); }
        if (f.caso() != null) { sql.append(" and c.id = :caso"); params.put("caso", f.caso()); }
        if (f.email() != null) { sql.append(" and u.email = :email"); params.put("email", f.email().trim().toLowerCase(Locale.ROOT)); }
        if (f.faixa() != null) { sql.append(" and p.faixa = :faixa"); params.put("faixa", f.faixa()); }
        if (f.inicio() != null) { sql.append(" and p.instante >= :inicio"); params.put("inicio", Paginacao.inicioDoDia(f.inicio())); }
        if (f.fim() != null) { sql.append(" and p.instante < :fim"); params.put("fim", Paginacao.fimExclusivo(f.fim())); }
        return new Onde(sql.toString(), params);
    }
    private static <T> TypedQuery<T> com(TypedQuery<T> q, Map<String, Object> params) {
        params.forEach(q::setParameter);
        return q;
    }

    @Transactional(readOnly = true)
    public Paginacao.Pagina<Predicao> historico(FiltroPredicoes f, Paginacao.Pedido pedido) {
        var o = onde(f);
        var itens = com(em.createQuery("select p " + PREDICOES + o.jpql() + pedido.ordem("p.id"), PredicaoEntity.class), o.params())
            .setFirstResult((int) pedido.deslocamento()).setMaxResults((int) pedido.limite())
            .getResultList().stream().map(this::paraPredicao).toList();
        long total = pedido.paginado()
            ? com(em.createQuery("select count(p) from PredicaoEntity p join p.usuario u join p.caso c where 1=1" + o.jpql(), Long.class),
                  o.params()).getSingleResult()
            : itens.size();
        return new Paginacao.Pagina<>(itens, total, pedido);
    }

    /** Predições para exportação, mais recentes primeiro, até {@link #TETO_EXPORTACAO} linhas. */
    @Transactional(readOnly = true)
    public List<Predicao> exportar(FiltroPredicoes f) {
        var o = onde(f);
        return com(em.createQuery("select p " + PREDICOES + o.jpql() + " order by p.id desc", PredicaoEntity.class), o.params())
            .setMaxResults(TETO_EXPORTACAO).getResultList().stream().map(this::paraPredicao).toList();
    }

    @Transactional
    public void revisar(long id, long usuario) {
        predicoes.doUsuario(id, usuario).orElseThrow(CasoRepository::ausente).solicitarRevisao();
    }

    public static Erros.NaoEncontrado ausente() { return new Erros.NaoEncontrado("Registro não encontrado."); }

    /** Sem linha alterada: 409 se o caso do solicitante já está arquivado, 404 nos demais casos. */
    private RuntimeException semAlteracao(long id, long usuario, String acao) {
        if (arquivado(id, usuario))
            return new Erros.Conflito("O registro já está arquivado e não pode ser " + acao + ".");
        return ausente();
    }
}
