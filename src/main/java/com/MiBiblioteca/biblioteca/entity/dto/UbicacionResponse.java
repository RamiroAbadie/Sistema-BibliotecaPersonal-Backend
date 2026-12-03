package com.MiBiblioteca.biblioteca.entity.dto;

import com.MiBiblioteca.biblioteca.enums.TipoLugar;

import lombok.Data;

@Data
public class UbicacionResponse {
    private Long idUbicacion;
    /** Número dentro del lugar (1 = el de abajo a la izquierda). */
    private Integer estante;
    /** «Estante 2», «Nivel 1», un nombre propio, o null si el lugar tiene una sola parte. */
    private String etiqueta;
    private Long idBiblioteca;
    private String biblioteca;
    private TipoLugar tipo;
}
