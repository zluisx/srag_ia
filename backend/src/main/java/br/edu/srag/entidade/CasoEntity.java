package br.edu.srag.entidade;

import jakarta.persistence.*;
import java.time.OffsetDateTime;

/** Registro de admissão de um solicitante. A ficha fica em JSON e a exclusão é lógica. */
@Entity
@Table(name = "casos")
public class CasoEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id", nullable = false)
    private UsuarioEntity usuario;
    @Column(nullable = false, length = 2000)
    private String entrada;
    @Column(nullable = false)
    private boolean excluido;
    @Column(name = "excluido_em")
    private OffsetDateTime excluidoEm;
    @Column(name = "excluido_por")
    private Long excluidoPor;

    protected CasoEntity() {}
    public CasoEntity(UsuarioEntity usuario, String entrada) { this.usuario = usuario; this.entrada = entrada; }

    public Long getId() { return id; }
    public UsuarioEntity getUsuario() { return usuario; }
    public String getEntrada() { return entrada; }
    public void setEntrada(String entrada) { this.entrada = entrada; }
    public boolean isExcluido() { return excluido; }
    public void arquivar(long por) { this.excluido = true; this.excluidoEm = OffsetDateTime.now(); this.excluidoPor = por; }
}
