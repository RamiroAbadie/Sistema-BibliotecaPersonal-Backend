package com.MiBiblioteca.biblioteca.entity.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;

/** Género de un libro: existente ({@code idGenero}) o nuevo ({@code descripcion}). */
@Data
public class GeneroInput {
    private Long idGenero;

    @Size(max = 255, message = "El género puede tener hasta 255 caracteres")
    private String descripcion;
}
