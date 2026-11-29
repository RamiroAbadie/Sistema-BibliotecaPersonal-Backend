package com.MiBiblioteca.biblioteca.entity.dto;

import com.MiBiblioteca.biblioteca.enums.Sexo;

import jakarta.validation.constraints.Size;
import lombok.Data;

/** Autor de un libro: existente ({@code idAutor}) o nuevo (nombre, sexo y país). */
@Data
public class AutorInput {
    private Long idAutor;

    @Size(max = 255, message = "El nombre puede tener hasta 255 caracteres")
    private String nombre;
    private Sexo sexo;
    /** País existente. */
    private Long paisId;
    /** O país nuevo / buscado por nombre (si ya existe uno igual se reutiliza). */
    @Size(max = 255, message = "El país puede tener hasta 255 caracteres")
    private String paisNombre;
}
