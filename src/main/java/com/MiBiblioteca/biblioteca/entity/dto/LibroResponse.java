package com.MiBiblioteca.biblioteca.entity.dto;

import java.util.List;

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
    private UbicacionResponse ubicacion;
    private List<AutorResponse> autores;
    private List<GeneroResponse> generos;
    private List<EditorialResponse> editoriales;
}
