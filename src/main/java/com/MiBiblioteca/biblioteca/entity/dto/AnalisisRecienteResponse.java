package com.MiBiblioteca.biblioteca.entity.dto;

import java.time.Instant;
import java.util.List;

/**
 * Una foto del historial de análisis, para elegirla y retomar la carga.
 * {@code libroId}: el libro que se guardó con este análisis; null = pendiente de cargar.
 */
public record AnalisisRecienteResponse(Long id, String titulo, List<String> autores, boolean sinAutor, Instant fecha,
                                       Long libroId) { }
