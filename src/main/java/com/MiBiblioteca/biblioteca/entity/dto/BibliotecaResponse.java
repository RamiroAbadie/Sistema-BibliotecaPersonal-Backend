package com.MiBiblioteca.biblioteca.entity.dto;

import java.util.List;

import lombok.Data;

@Data
public class BibliotecaResponse {
    private Long idBiblioteca;
    private String nombre;
    private Integer orden;
    private long cantidadLibros;
    /** Ordenados de abajo (estante 1) hacia arriba. */
    private List<EstanteResponse> estantes;

    @Data
    public static class EstanteResponse {
        private Long idUbicacion;
        private Integer estante;
        private long cantidadLibros;
    }
}
