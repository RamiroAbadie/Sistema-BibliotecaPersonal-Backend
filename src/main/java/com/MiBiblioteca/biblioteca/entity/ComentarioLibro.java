package com.MiBiblioteca.biblioteca.entity;

import java.time.Instant;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/**
 * Lo que un perfil deja escrito sobre un libro para el resto de la casa. Se
 * borra con el libro (ON DELETE CASCADE, ver V10). Guarda el nombre del autor
 * de ese momento, como los eventos.
 */
@Getter
@Setter
@Entity
@Table(name = "comentario_libro")
public class ComentarioLibro {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idComentario;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_libro", nullable = false)
    private Libro libro;

    /** null si el perfil se borró después (queda autorNombre). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_autor")
    private Usuario autor;

    @Column(nullable = false)
    private String autorNombre;

    @Column(nullable = false, length = 2000)
    private String texto;

    /** Cuenta partes de la trama: se muestra tapado hasta que se pide verlo. */
    @Column(nullable = false)
    private boolean spoiler;

    @Column(nullable = false, columnDefinition = "datetime(6)")
    private Instant fecha;

    /** Última edición; null si nunca se editó. */
    @Column(columnDefinition = "datetime(6)")
    private Instant editado;

    @Column(unique = true, length = 64)
    private String clientRequestId;
}
