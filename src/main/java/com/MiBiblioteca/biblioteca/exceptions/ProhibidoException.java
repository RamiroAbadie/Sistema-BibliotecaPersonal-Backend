package com.MiBiblioteca.biblioteca.exceptions;

/** El perfil activo no puede hacer esto (403). Ej.: editar el comentario de otra persona. */
public class ProhibidoException extends RuntimeException {

    public ProhibidoException(String message) {
        super(message);
    }
}
