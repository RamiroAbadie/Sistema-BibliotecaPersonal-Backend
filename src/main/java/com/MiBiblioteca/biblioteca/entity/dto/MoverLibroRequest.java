package com.MiBiblioteca.biblioteca.entity.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** PATCH /api/libros/{id}/ubicacion — cambiar un libro de estante sin reenviar todo el libro. */
@Data
public class MoverLibroRequest {
    @NotNull(message = "Elegí el estante de destino")
    private Long ubicacionId;

    /** Opcional: un reintento con el mismo valor no registra otro movimiento. */
    @Size(max = 64)
    @Pattern(regexp = "[A-Za-z0-9-]*", message = "clientRequestId inválido")
    private String clientRequestId;
}
