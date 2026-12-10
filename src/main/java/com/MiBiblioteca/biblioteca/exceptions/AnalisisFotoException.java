package com.MiBiblioteca.biblioteca.exceptions;

import org.springframework.http.HttpStatus;

import lombok.Getter;

/**
 * Error recuperable del análisis de foto (foto inválida, OpenAI sin configurar
 * o fallando). El mensaje se muestra tal cual: no debe contener datos sensibles.
 *
 * {@code transitorio}: el pedido no llegó a procesarse (OpenAI saturado,
 * error de su lado o sin conexión), así que reintentarlo en un rato no paga
 * nada dos veces. Lo usa la cola de fotos para reintentar sola.
 */
@Getter
public class AnalisisFotoException extends RuntimeException {

    private final HttpStatus status;
    private final String code;
    private final boolean transitorio;

    public AnalisisFotoException(HttpStatus status, String code, String message) {
        this(status, code, message, false);
    }

    public AnalisisFotoException(HttpStatus status, String code, String message, boolean transitorio) {
        super(message);
        this.status = status;
        this.code = code;
        this.transitorio = transitorio;
    }
}
