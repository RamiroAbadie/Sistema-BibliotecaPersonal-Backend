package com.MiBiblioteca.biblioteca.entity.dto;

import lombok.Data;

/** Un perfil de la casa tal como se muestra en el selector y en la navegación (sin datos personales). */
@Data
public class PerfilResponse {
    private Long idUsuario;
    private String nombre;
    /** Clave del avatar (color + ícono); el frontend elige uno por defecto si es null. */
    private String avatar;
    private Integer orden;
}
