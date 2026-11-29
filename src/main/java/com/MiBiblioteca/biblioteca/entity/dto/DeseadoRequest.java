package com.MiBiblioteca.biblioteca.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class DeseadoRequest {
    @NotBlank(message = "El titulo no puede estar vacio")
    @Size(max = 255)
    private String titulo;

    // Opcional, igual que en la base: se puede desear un libro sin saber el autor
    @Size(max = 255)
    private String autor;
}
