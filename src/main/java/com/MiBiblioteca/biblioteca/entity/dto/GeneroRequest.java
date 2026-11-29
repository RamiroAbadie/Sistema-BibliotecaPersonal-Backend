package com.MiBiblioteca.biblioteca.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class GeneroRequest {
    @NotBlank(message = "La descripcion es obligatoria")
    @Size(max = 255)
    private String descripcion;
}
