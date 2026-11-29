package com.MiBiblioteca.biblioteca.exceptions;

import org.springframework.http.HttpStatus;

import lombok.Getter;

/**
 * Error recuperable del análisis de foto (foto inválida, OpenAI sin configurar
 * o fallando). El mensaje se muestra tal cual: no debe contener datos sensibles.
 */
@Getter
public class AnalisisFotoException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    public AnalisisFotoException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }
}
