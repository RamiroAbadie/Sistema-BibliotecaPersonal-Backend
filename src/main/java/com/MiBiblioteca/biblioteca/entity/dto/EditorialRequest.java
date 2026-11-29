package com.MiBiblioteca.biblioteca.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class EditorialRequest {
    @NotBlank(message = "El nombre no puede estar vacio")
    @Size(max = 255)
    private String nombre;

    @Positive
    @NotNull(message = "El paisId no puede ser nulo")
    private Long paisId;  // FK con País
}
