package br.edu.srag.entidade;

import jakarta.persistence.*;
import java.time.OffsetDateTime;

/** Linha da trilha de auditoria. Só recebe inserções. */
@Entity
@Table(name = "operacoes_auditoria")
public class OperacaoEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, length = 40)
    private String acao;
    @Column(nullable = false, length = 30)
    private String entidade;
    @Column(name = "entidade_id")
    private Long entidadeId;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id")
    private UsuarioEntity usuario;
    @Column(nullable = false)
    private OffsetDateTime instante = OffsetDateTime.now();
    @Column(length = 300)
    private String detalhe;

    protected OperacaoEntity() {}
    public OperacaoEntity(String acao, String entidade, Long entidadeId, UsuarioEntity usuario, String detalhe) {
        this.acao = acao; this.entidade = entidade; this.entidadeId = entidadeId; this.usuario = usuario; this.detalhe = detalhe;
    }

    public Long getId() { return id; }
    public String getAcao() { return acao; }
    public String getEntidade() { return entidade; }
    public Long getEntidadeId() { return entidadeId; }
    public UsuarioEntity getUsuario() { return usuario; }
    public OffsetDateTime getInstante() { return instante; }
    public String getDetalhe() { return detalhe; }
}
