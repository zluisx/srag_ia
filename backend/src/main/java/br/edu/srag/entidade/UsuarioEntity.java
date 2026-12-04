package br.edu.srag.entidade;

import jakarta.persistence.*;

/** Conta de acesso. A senha guarda só o hash BCrypt. */
@Entity
@Table(name = "usuarios")
public class UsuarioEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, unique = true, length = 255)
    private String email;
    @Column(nullable = false, length = 100)
    private String senha;
    @Column(nullable = false, length = 12)
    private String perfil;
    @Column(nullable = false)
    private boolean ativo = true;

    protected UsuarioEntity() {}
    public UsuarioEntity(String email, String senha, String perfil) { this.email = email; this.senha = senha; this.perfil = perfil; }

    public Long getId() { return id; }
    public String getEmail() { return email; }
    public String getSenha() { return senha; }
    public String getPerfil() { return perfil; }
    public void setPerfil(String perfil) { this.perfil = perfil; }
    public boolean isAtivo() { return ativo; }
    public void setAtivo(boolean ativo) { this.ativo = ativo; }
}
