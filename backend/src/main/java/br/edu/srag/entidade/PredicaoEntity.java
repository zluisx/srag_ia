package br.edu.srag.entidade;

import jakarta.persistence.*;
import java.time.OffsetDateTime;

/** Resultado do modelo para um caso, com o retrato da ficha usada. Só o pedido de revisão pode alterá-lo. */
@Entity
@Table(name = "predicoes")
public class PredicaoEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "caso_id", nullable = false)
    private CasoEntity caso;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id", nullable = false)
    private UsuarioEntity usuario;
    @Column(nullable = false, length = 2000)
    private String entrada;
    @Column(nullable = false, length = 4000)
    private String resultado;
    @Column(nullable = false, length = 10)
    private String faixa;
    @Column(nullable = false, length = 60)
    private String versao;
    @Column(nullable = false)
    private OffsetDateTime instante;
    @Column(nullable = false)
    private boolean revisao;

    protected PredicaoEntity() {}
    public PredicaoEntity(CasoEntity caso, UsuarioEntity usuario, String entrada, String resultado, String faixa, String versao) {
        this.caso = caso; this.usuario = usuario; this.entrada = entrada; this.resultado = resultado;
        this.faixa = faixa; this.versao = versao; this.instante = OffsetDateTime.now().truncatedTo(java.time.temporal.ChronoUnit.MICROS);
    }

    public Long getId() { return id; }
    public CasoEntity getCaso() { return caso; }
    public UsuarioEntity getUsuario() { return usuario; }
    public String getEntrada() { return entrada; }
    public String getResultado() { return resultado; }
    public OffsetDateTime getInstante() { return instante; }
    public boolean isRevisao() { return revisao; }
    public void solicitarRevisao() { this.revisao = true; }
}
