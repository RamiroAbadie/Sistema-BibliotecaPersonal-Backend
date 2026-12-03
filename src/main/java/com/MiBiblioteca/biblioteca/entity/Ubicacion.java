package com.MiBiblioteca.biblioteca.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/**
 * Una parte concreta de un lugar: un estante de una biblioteca, un nivel de
 * una mesa, una caja. Se dibuja en una grilla: columna desde la izquierda y
 * fila desde abajo, ancho y alto en celdas. El número de estante se recalcula
 * por posición: el 1 es el de abajo a la izquierda.
 */
@Getter
@Setter
@Entity
public class Ubicacion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idUbicacion;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "idBiblioteca", nullable = false)
    private Biblioteca biblioteca;

    @Column(nullable = false)
    private Integer estante;

    @Column(nullable = false)
    private Integer columna = 0;

    @Column(nullable = false)
    private Integer fila = 0;

    @Column(nullable = false)
    private Integer ancho = 2;

    @Column(nullable = false)
    private Integer alto = 1;

    /** Nombre propio opcional («Cubo rojo», «Cajón de arriba»). */
    @Column(length = 40)
    private String nombre;

    /** #RRGGBB del fondo de este estante; null = el del mueble. */
    @Column(length = 7)
    private String color;

    /**
     * Cómo se lo nombra junto al lugar: su nombre propio, «Estante 2» /
     * «Nivel 1»... según el tipo, o null si el lugar tiene una sola parte (con
     * el nombre del lugar alcanza: «Mesa de luz»).
     */
    public String etiqueta() {
        if (nombre != null) return nombre;
        if (biblioteca.getEstantes().size() <= 1) return null;
        return biblioteca.getTipo().parte() + " " + estante;
    }

    /** «Living · Estante 2», o solo «Mesa de luz». */
    public String lugarCompleto() {
        String etiqueta = etiqueta();
        return biblioteca.getNombre() + (etiqueta != null ? " · " + etiqueta : "");
    }
}
