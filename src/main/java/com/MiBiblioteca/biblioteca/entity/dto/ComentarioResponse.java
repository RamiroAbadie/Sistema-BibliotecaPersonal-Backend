package com.MiBiblioteca.biblioteca.entity.dto;

import java.time.Instant;

import lombok.Data;

@Data
public class ComentarioResponse {
    private Long idComentario;
    private Long idLibro;
    /** Quién lo escribió. idUsuario null si ese perfil ya no existe (queda el nombre). */
    private PerfilResponse autor;
    private String texto;
    private boolean spoiler;
    private Instant fecha;
    /** Última edición; null si nunca se editó. */
    private Instant editado;
}
