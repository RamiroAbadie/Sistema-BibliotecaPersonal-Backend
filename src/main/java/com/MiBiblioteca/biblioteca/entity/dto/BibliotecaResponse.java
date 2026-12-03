package com.MiBiblioteca.biblioteca.entity.dto;

import java.util.List;

import lombok.Data;

@Data
public class BibliotecaResponse {
    private Long idBiblioteca;
    private String nombre;
    private Integer orden;
    /** Libros que están físicamente en sus estantes. */
    private long cantidadLibros;
    /** Libros de estos estantes que ahora están afuera (con alguien). */
    private long cantidadFuera;
    /** Ordenados de abajo (estante 1) hacia arriba. */
    private List<EstanteResponse> estantes;

    @Data
    public static class EstanteResponse {
        private Long idUbicacion;
        private Integer estante;
        /** Presentes en el estante. */
        private long cantidadLibros;
        /** Su estante habitual es este, pero ahora están afuera. */
        private long cantidadFuera;
    }
}
