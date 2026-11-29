package com.MiBiblioteca.biblioteca.entity.dto;

import lombok.Data;

@Data
public class UbicacionResponse {
    private Long idUbicacion;
    /** Número de estante dentro de la biblioteca (1 = el de más abajo). */
    private Integer estante;
    private Long idBiblioteca;
    private String biblioteca;
}
