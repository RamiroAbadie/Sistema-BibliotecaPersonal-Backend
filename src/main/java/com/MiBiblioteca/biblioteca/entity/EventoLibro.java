package com.MiBiblioteca.biblioteca.entity;

import java.time.Instant;

import com.MiBiblioteca.biblioteca.enums.TipoEvento;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/**
 * Algo que pasó con un libro. Inmutable una vez guardado.
 *
 * Guarda los nombres de ese momento (libro, persona, biblioteca y estante)
 * además de las referencias: si se renombra una biblioteca o un perfil, o se
 * borra el libro, el evento conserva su significado. Las referencias quedan en
 * null si el registro referenciado se borra (ON DELETE SET NULL, ver V6).
 */
@Getter
@Setter
@Entity
@Table(name = "evento_libro")
public class EventoLibro {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idEvento;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TipoEvento tipo;

    @Column(nullable = false, columnDefinition = "datetime(6)")
    private Instant fecha;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_libro")
    private Libro libro;

    @Column(nullable = false)
    private String libroTitulo;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_actor")
    private Usuario actor;

    @Column(nullable = false)
    private String actorNombre;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_tenedor")
    private Usuario tenedor;

    private String tenedorNombre;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_ubicacion_origen")
    private Ubicacion origen;

    @Column(length = 100)
    private String origenBiblioteca;

    private Integer origenEstante;

    /** «Estante 2», «Nivel de abajo»; null si el lugar tenía una sola parte. */
    @Column(length = 60)
    private String origenEtiqueta;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_ubicacion_destino")
    private Ubicacion destino;

    @Column(length = 100)
    private String destinoBiblioteca;

    private Integer destinoEstante;

    @Column(length = 60)
    private String destinoEtiqueta;

    @Column(unique = true, length = 64)
    private String clientRequestId;
}
