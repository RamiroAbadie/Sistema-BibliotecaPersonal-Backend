package com.MiBiblioteca.biblioteca.entity.dto;

import jakarta.validation.constraints.*;
import lombok.Data;

@Data
public class SelloRequest {

    @NotBlank(message = "Poné el nombre de la biblioteca")
    @Size(max = 60, message = "El nombre puede tener hasta 60 caracteres")
    private String nombre;

    /** «Ex libris», «De la biblioteca de»… Opcional. */
    @Size(max = 30, message = "El lema puede tener hasta 30 caracteres")
    private String lema;

    @NotBlank(message = "Elegí un logo")
    @Pattern(regexp = "[a-z][a-z0-9-]{0,29}", message = "Logo desconocido")
    private String logo;

    @Pattern(regexp = "\\p{L}{1,3}", message = "Las iniciales son de 1 a 3 letras")
    private String iniciales;

    @NotBlank(message = "Elegí un color")
    @Pattern(regexp = "[a-z][a-z0-9-]{0,29}", message = "Color desconocido")
    private String tinta;

    /** Vacía = la dirección con la que se abrió la app. */
    @Size(max = 200, message = "La dirección puede tener hasta 200 caracteres")
    private String direccion;
}
