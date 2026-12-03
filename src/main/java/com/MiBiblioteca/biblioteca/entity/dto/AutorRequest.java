package com.MiBiblioteca.biblioteca.entity.dto;

import com.MiBiblioteca.biblioteca.enums.Sexo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class AutorRequest {
    @NotBlank(message = "El nombre es obligatorio")
    @Size(max = 255)
    private String nombre;

    // Obligatorio por API a propósito: la columna admite null solo por datos
    // viejos. Un libro sin autor no usa un autor comodín: ver LibroRequest.sinAutor.
    @NotNull(message = "El sexo es obligatorio")
    private Sexo sexo;

    @NotNull(message = "El paisId no puede ser nulo")
    @Positive
    private Long paisId;
}
