package com.MiBiblioteca.biblioteca.exceptions;

import org.springframework.http.HttpStatus;

import lombok.Getter;

/**
 * La operación registra actividad y necesita saber quién la hace: falta el
 * perfil activo (400 PERFIL_REQUERIDO) o ese perfil ya no existe
 * (409 PERFIL_INEXISTENTE: el frontend vuelve al selector de perfiles).
 */
@Getter
public class PerfilException extends RuntimeException {

    public static final String HEADER = "X-Perfil-Id";

    private final HttpStatus status;
    private final String code;

    private PerfilException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public static PerfilException requerido() {
        return new PerfilException(HttpStatus.BAD_REQUEST, "PERFIL_REQUERIDO",
                "Elegí quién está usando la biblioteca antes de registrar cambios.");
    }

    public static PerfilException inexistente() {
        return new PerfilException(HttpStatus.CONFLICT, "PERFIL_INEXISTENTE",
                "El perfil con el que estás usando la biblioteca ya no existe. Elegí otro.");
    }
}
