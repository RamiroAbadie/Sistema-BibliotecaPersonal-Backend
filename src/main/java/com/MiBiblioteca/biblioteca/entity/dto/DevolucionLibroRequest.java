package com.MiBiblioteca.biblioteca.entity.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * POST /api/libros/{id}/devolucion — volver a poner el ejemplar en un estante.
 * Sin ubicacionId vuelve a su estante habitual; con otro estante, ese pasa a
 * ser el habitual. Con terminado, quien lo tenía queda como lector.
 */
@Data
public class DevolucionLibroRequest {

    private Long ubicacionId;

    /** Quien lo tenía lo terminó de leer: queda anotado como leído por esa persona. */
    private boolean terminado;

    @Size(max = 64)
    @Pattern(regexp = "[A-Za-z0-9-]*", message = "clientRequestId inválido")
    private String clientRequestId;
}
