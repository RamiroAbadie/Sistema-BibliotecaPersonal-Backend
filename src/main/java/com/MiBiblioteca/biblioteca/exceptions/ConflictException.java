package com.MiBiblioteca.biblioteca.exceptions;

/** La operación choca con el estado actual de los datos (409). Ej.: borrar un autor con libros. */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
