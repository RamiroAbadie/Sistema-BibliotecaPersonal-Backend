package com.MiBiblioteca.biblioteca.entity.dto;

import java.util.List;

import com.MiBiblioteca.biblioteca.enums.TipoLugar;

import lombok.Data;

@Data
public class BibliotecaResponse {
    private Long idBiblioteca;
    private String nombre;
    private Integer orden;
    private TipoLugar tipo;
    /** #RRGGBB del mueble; null = la madera del tema. */
    private String color;
    /** Tamaño de la grilla en celdas (lo que ocupan sus estantes). */
    private int columnas;
    private int filas;
    /** Libros que están físicamente en sus estantes. */
    private long cantidadLibros;
    /** Libros de estos estantes que ahora están afuera (con alguien). */
    private long cantidadFuera;
    /** Ordenados por número: de abajo a la izquierda (1) hacia arriba. */
    private List<EstanteResponse> estantes;

    @Data
    public static class EstanteResponse {
        private Long idUbicacion;
        private Integer estante;
        /** «Estante 2», «Nivel 1», su nombre propio, o null si el lugar tiene una sola parte. */
        private String etiqueta;
        /** Nombre propio, si tiene. */
        private String nombre;
        /** #RRGGBB del fondo; null = el del mueble. */
        private String color;
        /** Columna desde la izquierda y fila desde abajo, en celdas (desde 0). */
        private int columna;
        private int fila;
        private int ancho;
        private int alto;
        /** Presentes en el estante. */
        private long cantidadLibros;
        /** Su estante habitual es este, pero ahora están afuera. */
        private long cantidadFuera;
    }
}
