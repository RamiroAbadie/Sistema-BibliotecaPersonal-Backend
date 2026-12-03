package com.MiBiblioteca.biblioteca.entity.dto;

import com.MiBiblioteca.biblioteca.enums.EstadoLibro;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * POST /api/libros/{id}/salida — sacar el ejemplar del estante.
 * modo LEYENDO = «Lo estoy leyendo»; FUERA = sacado sin empezar a leerlo.
 * Quién lo registra sale del perfil activo (X-Perfil-Id); quién lo tiene es
 * tenedorId, o el mismo perfil activo si no se manda.
 */
@Data
public class SalidaLibroRequest {

    @NotNull(message = "Indicá si lo vas a leer o solo sale del estante")
    private EstadoLibro modo;

    private Long tenedorId;

    /** Identificador del toque: un reintento con el mismo valor no registra otro evento. */
    @Size(max = 64)
    @Pattern(regexp = "[A-Za-z0-9-]*", message = "clientRequestId inválido")
    private String clientRequestId;
}
