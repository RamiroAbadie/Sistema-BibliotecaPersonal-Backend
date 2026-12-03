package com.MiBiblioteca.biblioteca.entity.dto;

import java.util.List;

import com.MiBiblioteca.biblioteca.enums.TipoLugar;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.Data;

/**
 * Crear o editar un lugar. La forma se manda de una de dos maneras:
 * <ul>
 *   <li>{@code estantes}: la grilla completa. Los que traen idUbicacion se
 *   conservan (con sus libros), los nuevos van sin id y los que faltan se
 *   quitan (solo si están vacíos).</li>
 *   <li>{@code cantidadEstantes}: una columna de N estantes iguales; al
 *   editar, agrega arriba o quita los de número más alto.</li>
 * </ul>
 * tipo null conserva el actual (o BIBLIOTECA al crear); color null es la
 * madera del tema.
 */
@Data
public class BibliotecaRequest {
    public static final int MAX_ESTANTES = 40;
    public static final int MAX_COLUMNAS = 12;
    public static final int MAX_FILAS = 40;
    public static final String COLOR = "^#[0-9a-fA-F]{6}$";

    @NotBlank(message = "Ingresá un nombre para la biblioteca")
    @Size(max = 100, message = "El nombre puede tener hasta 100 caracteres")
    private String nombre;

    private TipoLugar tipo;

    @Pattern(regexp = COLOR, message = "Elegí un color de la lista")
    private String color;

    @Min(value = 1, message = "Tiene que tener al menos 1 estante")
    @Max(value = MAX_ESTANTES, message = "Hasta " + MAX_ESTANTES + " estantes")
    private Integer cantidadEstantes;

    @Valid
    @Size(min = 1, max = MAX_ESTANTES, message = "Tiene que tener entre 1 y " + MAX_ESTANTES + " estantes")
    private List<EstanteRequest> estantes;

    @Data
    public static class EstanteRequest {
        /** null = estante nuevo. */
        private Long idUbicacion;

        @NotNull @Min(0) @Max(MAX_COLUMNAS - 1)
        private Integer columna;

        /** Desde abajo: 0 es la fila de más abajo. */
        @NotNull @Min(0) @Max(MAX_FILAS - 1)
        private Integer fila;

        @NotNull @Min(1) @Max(MAX_COLUMNAS)
        private Integer ancho;

        @NotNull @Min(1) @Max(MAX_FILAS)
        private Integer alto;

        @Size(max = 40, message = "El nombre del estante puede tener hasta 40 caracteres")
        private String nombre;

        @Pattern(regexp = COLOR, message = "Elegí un color de la lista")
        private String color;
    }
}
