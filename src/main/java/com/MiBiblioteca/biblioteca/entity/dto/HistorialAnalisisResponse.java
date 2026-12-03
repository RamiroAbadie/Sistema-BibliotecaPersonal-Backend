package com.MiBiblioteca.biblioteca.entity.dto;

import java.util.List;

/**
 * Historial de análisis. {@code enCurso}: análisis que el servidor todavía
 * está esperando de la IA (p. ej. uno cancelado en el navegador, que igual
 * termina y se guarda); mientras sea mayor a 0 conviene volver a consultar.
 */
public record HistorialAnalisisResponse(int enCurso, List<AnalisisRecienteResponse> analisis) { }
