package com.MiBiblioteca.biblioteca.exceptions;

import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Formato único de error de la API.
 *
 * @param code        identificador estable para que el frontend decida qué mostrar
 * @param message     texto en español apto para mostrar a la persona
 * @param fieldErrors errores por campo (ruta del campo → mensaje), solo en validaciones
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiError(int status, String code, String message, Map<String, String> fieldErrors) {

    public static ApiError of(int status, String code, String message) {
        return new ApiError(status, code, message, null);
    }
}
