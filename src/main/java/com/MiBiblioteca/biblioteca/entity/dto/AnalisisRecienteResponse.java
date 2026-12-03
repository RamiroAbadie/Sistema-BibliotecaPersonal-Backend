package com.MiBiblioteca.biblioteca.entity.dto;

import java.time.Instant;
import java.util.List;

/** Una foto del historial de análisis, para elegirla y retomar la carga. */
public record AnalisisRecienteResponse(Long id, String titulo, List<String> autores, boolean sinAutor, Instant fecha) { }
