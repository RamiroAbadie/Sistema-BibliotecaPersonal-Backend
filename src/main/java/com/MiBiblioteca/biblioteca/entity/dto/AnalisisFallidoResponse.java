package com.MiBiblioteca.biblioteca.entity.dto;

import java.time.Instant;

/**
 * Una foto de la cola cuyo análisis falló (p. ej. no se vio un libro, o OpenAI
 * no respondió). Se puede reintentar o descartar; vive en memoria del servidor.
 */
public record AnalisisFallidoResponse(String id, String code, String message, Instant fecha) { }
