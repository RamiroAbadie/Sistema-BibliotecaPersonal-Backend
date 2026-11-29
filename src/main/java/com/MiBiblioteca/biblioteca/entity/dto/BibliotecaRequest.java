package com.MiBiblioteca.biblioteca.entity.dto;

import jakarta.validation.constraints.*;
import lombok.Data;

@Data
public class BibliotecaRequest {
    public static final int MAX_ESTANTES = 40;

    @NotBlank(message = "Ingresá un nombre para la biblioteca")
    @Size(max = 100, message = "El nombre puede tener hasta 100 caracteres")
    private String nombre;

    @NotNull(message = "Indicá cuántos estantes tiene")
    @Min(value = 1, message = "Tiene que tener al menos 1 estante")
    @Max(value = MAX_ESTANTES, message = "Hasta " + MAX_ESTANTES + " estantes")
    private Integer cantidadEstantes;
}
