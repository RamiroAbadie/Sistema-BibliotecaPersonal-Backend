package com.MiBiblioteca.biblioteca.exceptions;

import java.util.Map;

import lombok.Getter;

/** Validaciones de negocio que no expresa Bean Validation; se responden como 400 por campo. */
@Getter
public class InvalidRequestException extends RuntimeException {

    private final Map<String, String> fieldErrors;

    public InvalidRequestException(Map<String, String> fieldErrors) {
        super("Hay datos para revisar");
        this.fieldErrors = Map.copyOf(fieldErrors);
    }
}
