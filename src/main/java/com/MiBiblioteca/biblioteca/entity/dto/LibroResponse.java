package com.MiBiblioteca.biblioteca.entity.dto;

import java.time.Instant;
import java.util.List;

import com.MiBiblioteca.biblioteca.enums.EstadoLibro;

import lombok.Data;

/**
 * Las relaciones viajan con su ID (antes solo con el nombre): la edición usa
 * IDs estables y no se rompe con homónimos ni renombres.
 */
@Data
public class LibroResponse {
    private Long idLibro;
    private String titulo;
    private Integer paginas;
    /** Estante habitual: donde va el libro (también mientras está afuera). */
    private UbicacionResponse ubicacion;
    /**
     * Lugar dentro de ese estante (de izquierda a derecha; en una mesa o una
     * pila, de abajo hacia arriba), o null si no tiene. Solo importa el orden
     * entre los libros del mismo estante: puede haber saltos.
     */
    private Integer posicion;
    /** Hay un espacio vacío antes de este libro en el estante: empieza una tanda. */
    private boolean espacioAntes;
    /** Dónde está ahora: EN_ESTANTE, LEYENDO o FUERA. */
    private EstadoLibro estado;
    /** Quién lo tiene mientras está afuera. */
    private PerfilResponse tenedor;
    private Instant fueraDesde;
    /** Quiénes de la casa ya lo leyeron, en el orden de los perfiles. */
    private List<PerfilResponse> lectores;
    /** Mandarla en el PUT para detectar ediciones sobre datos viejos. */
    private Long version;
    private List<AutorResponse> autores;
    /** true si el libro no tiene autores (anónimo, institucional u obra colectiva). */
    private boolean sinAutor;
    private List<GeneroResponse> generos;
    private List<EditorialResponse> editoriales;
}
