package com.MiBiblioteca.biblioteca.entity.dto;

import java.time.Instant;

import com.MiBiblioteca.biblioteca.enums.TipoEvento;

import lombok.Data;

/**
 * Un evento del historial con los nombres de ese momento. Los IDs pueden ser
 * null si el registro se borró después (el libro, el perfil o el estante).
 */
@Data
public class EventoResponse {
    private Long idEvento;
    private TipoEvento tipo;
    private Instant fecha;
    private Long idLibro;
    private String libroTitulo;
    /** Quién registró la acción. */
    private Persona actor;
    /** Quién tiene (o tenía) el libro, si corresponde. */
    private Persona tenedor;
    /** De dónde salió. */
    private Lugar origen;
    /** Dónde quedó. */
    private Lugar destino;

    public record Persona(Long idUsuario, String nombre) { }

    /** etiqueta: cómo se llamaba el estante («Estante 2»); null si el lugar tenía una sola parte. */
    public record Lugar(Long idUbicacion, Long idBiblioteca, String biblioteca, Integer estante, String etiqueta) { }
}
