package com.MiBiblioteca.biblioteca.entity.dto;

import java.time.Instant;

/** Estado de la etiqueta QR de un libro (solo los libros que alguna vez tuvieron una). */
public record EtiquetaResponse(Long idLibro, boolean enHoja, Instant agregada, Instant impresa) { }
