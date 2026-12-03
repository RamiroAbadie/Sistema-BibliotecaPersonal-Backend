package com.MiBiblioteca.biblioteca.enums;

/** Dónde está el ejemplar físico respecto de su estante habitual. */
public enum EstadoLibro {
    /** En su estante habitual. */
    EN_ESTANTE,
    /** Afuera: alguien lo está leyendo. */
    LEYENDO,
    /** Afuera sin estar leyéndolo (prestado, en la mesa, para regalar…), con un responsable. */
    FUERA
}
