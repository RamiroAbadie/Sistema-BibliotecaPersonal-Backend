package com.MiBiblioteca.biblioteca.entity.dto;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.Data;

/**
 * Alta y edición completa de un libro.
 *
 * Las relaciones se mandan como lista de elementos que son, cada uno,
 * una referencia a algo existente (idAutor) o los datos de algo nuevo que se
 * crea en la misma transacción que el libro. Así el guardado es atómico: si el
 * libro no se puede guardar, no queda ningún autor/editorial/género huérfano.
 *
 * Las mismas reglas están replicadas en el frontend (src/domain/bookRules.js).
 */
@Data
@AutoresOSinAutor
public class LibroRequest {

    public static final int MAX_PAGINAS = 20000;

    @NotBlank(message = "Ingresá el título")
    @Size(max = 255, message = "El título puede tener hasta 255 caracteres")
    private String titulo;

    @NotNull(message = "Ingresá la cantidad de páginas")
    @Min(value = 1, message = "Las páginas tienen que ser un número mayor a 0")
    @Max(value = MAX_PAGINAS, message = "Las páginas no pueden superar " + MAX_PAGINAS)
    private Integer paginas;

    @NotNull(message = "Elegí en qué biblioteca y estante va el libro")
    private Long ubicacionId;

    /**
     * Vacía (o null) solo si {@link #sinAutor} es true ({@link AutoresOSinAutor}):
     * así un libro sin autores es siempre una decisión y no un olvido.
     */
    @Size(max = 20, message = "Hasta 20 autores por libro")
    private List<@Valid @NotNull AutorInput> autores;

    /** Libro sin autor: obra anónima, institucional (constituciones, leyes) o colectiva sin autor acreditado. */
    private boolean sinAutor;

    @NotEmpty(message = "Agregá al menos un género")
    @Size(max = 20, message = "Hasta 20 géneros por libro")
    private List<@Valid @NotNull GeneroInput> generos;

    @NotEmpty(message = "Agregá al menos una editorial")
    @Size(max = 20, message = "Hasta 20 editoriales por libro")
    private List<@Valid @NotNull EditorialInput> editoriales;

    /**
     * Opcional en el PUT: la {@code version} del libro que se estaba editando.
     * Si mientras tanto alguien lo movió, lo sacó o lo devolvió, una edición
     * que cambia la ubicación se rechaza en lugar de deshacer ese cambio.
     */
    private Long version;

    /**
     * Opcional, solo en el alta: el análisis de foto del que salió este libro.
     * Lo marca como ya cargado (deja de estar pendiente en la cola de fotos).
     */
    private Long analisisFotoId;

    /** Opcional. Identificador único del borrador para que un doble envío no duplique el libro. */
    @Size(max = 64)
    @Pattern(regexp = "[A-Za-z0-9-]*", message = "clientRequestId inválido")
    private String clientRequestId;
}
