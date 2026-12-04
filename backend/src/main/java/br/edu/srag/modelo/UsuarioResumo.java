package br.edu.srag.modelo;

/** Visão pública de um usuário, sem hash de senha. */
public record UsuarioResumo(long id, String email, String perfil, boolean ativo) {}
