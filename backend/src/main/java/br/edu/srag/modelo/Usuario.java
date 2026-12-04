package br.edu.srag.modelo;

/** Uso interno (login e validação do token). Contém o hash da senha e nunca sai em respostas. */
public record Usuario(long id, String email, String senha, String perfil, boolean ativo) {}
