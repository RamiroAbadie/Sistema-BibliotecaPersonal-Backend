package com.MiBiblioteca.biblioteca.enums;

/**
 * Qué clase de lugar es: cambia el dibujo y cómo se llama cada una de sus
 * partes cuando no tiene nombre propio («Estante 2», «Nivel 1»...).
 */
public enum TipoLugar {
    /** Biblioteca o estantería: libros parados en estantes. */
    BIBLIOTECA("Estante"),
    /** Mesa, escritorio, mesa de luz: libros apilados sobre cada nivel. */
    MESA("Nivel"),
    /** Caja, cajón, canasto. */
    CAJA("Caja"),
    /** Libros apilados en el piso, un sillón, un mueble cualquiera. */
    PILA("Pila");

    private final String parte;

    TipoLugar(String parte) {
        this.parte = parte;
    }

    /** Cómo se llama cada parte del lugar: «Estante», «Nivel», «Caja», «Pila». */
    public String parte() {
        return parte;
    }
}
