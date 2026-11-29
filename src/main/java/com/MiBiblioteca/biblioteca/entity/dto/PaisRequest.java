package com.MiBiblioteca.biblioteca.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class PaisRequest {
    @NotBlank(message = "El nombre no puede estar vacio")
    @Size(max = 255)
    private String nombre;
}
