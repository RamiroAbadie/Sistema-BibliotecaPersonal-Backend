package com.MiBiblioteca.biblioteca.entity.dto;

import java.util.List;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class EtiquetasRequest {
    public static final int MAXIMO = 5000;

    @NotEmpty(message = "Indicá al menos un libro")
    @Size(max = MAXIMO, message = "Hasta " + MAXIMO + " libros por vez")
    private List<@NotNull Long> ids;
}
