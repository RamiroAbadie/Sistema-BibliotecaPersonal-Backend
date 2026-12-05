package com.MiBiblioteca.biblioteca.entity.dto;

import java.util.List;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * PUT /api/bibliotecas/estantes/{idUbicacion}/orden — el orden real de los
 * libros en el estante. No hace falta ubicarlos a todos: los del estante que
 * no están en la lista quedan sin lugar. Vacía = el estante sin orden. Con
 * espacios se separan tandas.
 */
@Data
public class OrdenEstanteRequest {
    public static final int MAXIMO = 2000;

    /** IDs de los libros, de izquierda a derecha (en una mesa o una pila, de abajo hacia arriba). */
    @NotNull(message = "Indicá el orden de los libros")
    @Size(max = MAXIMO, message = "Hasta " + MAXIMO + " libros por estante")
    private List<@NotNull Long> libros;

    /**
     * Opcional: los libros de la lista que tienen un espacio vacío antes (ahí
     * empieza una tanda). Tienen que estar en libros; antes del primero no cuenta.
     */
    @Size(max = MAXIMO, message = "Hasta " + MAXIMO + " espacios por estante")
    private List<@NotNull Long> espacios;
}
