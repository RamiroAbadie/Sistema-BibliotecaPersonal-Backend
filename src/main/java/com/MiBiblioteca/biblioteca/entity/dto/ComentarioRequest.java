package com.MiBiblioteca.biblioteca.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** POST/PUT /api/libros/{id}/comentarios — el autor es el perfil activo (X-Perfil-Id). */
@Data
public class ComentarioRequest {

    @NotBlank(message = "Escribí el comentario")
    @Size(max = 2000, message = "El comentario puede tener hasta 2000 caracteres")
    private String texto;

    /** Cuenta partes de la trama. */
    private boolean spoiler;

    /** Solo en el alta: un reintento con el mismo valor no crea otro comentario. */
    @Size(max = 64)
    @Pattern(regexp = "[A-Za-z0-9-]*", message = "clientRequestId inválido")
    private String clientRequestId;
}
