package com.MiBiblioteca.biblioteca.entity.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** PATCH /api/libros/{id}/ubicacion — cambiar un libro de estante sin reenviar todo el libro. */
@Data
public class MoverLibroRequest {
    @NotNull(message = "Elegí el estante de destino")
    private Long ubicacionId;
}
