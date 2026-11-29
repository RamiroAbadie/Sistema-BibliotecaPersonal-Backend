package com.MiBiblioteca.biblioteca.entity.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;

/** Editorial de un libro: existente ({@code idEditorial}) o nueva (nombre y país). */
@Data
public class EditorialInput {
    private Long idEditorial;

    @Size(max = 255, message = "El nombre puede tener hasta 255 caracteres")
    private String nombre;
    private Long paisId;
    @Size(max = 255, message = "El país puede tener hasta 255 caracteres")
    private String paisNombre;
}
