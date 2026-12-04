package br.edu.srag.entidade;

import jakarta.persistence.*;
import java.time.OffsetDateTime;

/** Refresh token opaco. Só o hash SHA-256 é guardado e cada uso revoga o token e aponta o substituto. */
@Entity
@Table(name = "refresh_tokens")
public class RefreshTokenEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id", nullable = false)
    private UsuarioEntity usuario;
    @Column(nullable = false, unique = true, length = 64)
    private String hash;
    @Column(name = "criado_em", nullable = false)
    private OffsetDateTime criadoEm = OffsetDateTime.now();
    @Column(name = "expira_em", nullable = false)
    private OffsetDateTime expiraEm;
    @Column(name = "revogado_em")
    private OffsetDateTime revogadoEm;
    @Column(name = "substituido_por")
    private Long substituidoPor;

    protected RefreshTokenEntity() {}
    public RefreshTokenEntity(UsuarioEntity usuario, String hash, OffsetDateTime expiraEm) {
        this.usuario = usuario; this.hash = hash; this.expiraEm = expiraEm;
    }

    public Long getId() { return id; }
    public UsuarioEntity getUsuario() { return usuario; }
    public OffsetDateTime getExpiraEm() { return expiraEm; }
    public OffsetDateTime getRevogadoEm() { return revogadoEm; }
    public Long getSubstituidoPor() { return substituidoPor; }
    public void revogar() { this.revogadoEm = OffsetDateTime.now(); }
    public void substituirPor(long novo) { this.revogadoEm = OffsetDateTime.now(); this.substituidoPor = novo; }
}
