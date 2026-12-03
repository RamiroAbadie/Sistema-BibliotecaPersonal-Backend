package com.MiBiblioteca.biblioteca.enums;

/** Qué pasó con un libro (historial de la ficha y actividad reciente). */
public enum TipoEvento {
    /** Se cargó en un estante. */
    AGREGADO,
    /** Cambió de estante estando en la biblioteca (o por una edición que cambió la ubicación). */
    MOVIDO,
    /** Alguien lo sacó para leerlo. */
    LEYENDO,
    /** Alguien lo sacó del estante sin empezar a leerlo. */
    FUERA,
    /** Volvió a un estante (el habitual u otro, que pasa a ser el habitual). */
    DEVUELTO,
    /** Se borró del catálogo. */
    ELIMINADO
}
