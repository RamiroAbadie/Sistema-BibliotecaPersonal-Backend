package com.MiBiblioteca.biblioteca.entity.dto;

import java.util.List;

/**
 * Historial de análisis. {@code enCurso}: fotos que el servidor todavía está
 * analizando o tiene en la cola (también una cancelada en el navegador, que
 * igual termina y se guarda); mientras sea mayor a 0 conviene volver a
 * consultar. {@code fallidos}: fotos de la cola que no se pudieron analizar.
 */
public record HistorialAnalisisResponse(int enCurso, List<AnalisisRecienteResponse> analisis,
                                        List<AnalisisFallidoResponse> fallidos) { }
