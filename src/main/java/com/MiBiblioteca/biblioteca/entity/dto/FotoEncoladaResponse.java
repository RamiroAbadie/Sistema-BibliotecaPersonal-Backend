package com.MiBiblioteca.biblioteca.entity.dto;

/**
 * Respuesta al sumar una foto a la cola de análisis.
 * EN_COLA: se va a analizar (o ya se está analizando); va a aparecer en el historial.
 * EN_CURSO: esa misma foto ya estaba en la cola: no se agrega de nuevo.
 * YA_ANALIZADA: esa misma foto ya está en el historial ({@code analisisId}): no se vuelve a pagar.
 */
public record FotoEncoladaResponse(Estado estado, Long analisisId) {

    public enum Estado { EN_COLA, EN_CURSO, YA_ANALIZADA }
}
