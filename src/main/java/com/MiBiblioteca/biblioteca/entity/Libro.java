package com.MiBiblioteca.biblioteca.entity;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.hibernate.annotations.OptimisticLock;

import com.MiBiblioteca.biblioteca.enums.EstadoLibro;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
public class Libro {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idLibro;

    @Column(nullable = false)
    private String titulo;

    private Integer paginas;

    /**
     * Estante habitual: donde va el libro. Se conserva mientras está afuera
     * para poder devolverlo (ver {@link #estado}).
     */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "idUbicacion", nullable = false)
    private Ubicacion ubicacion;

    /** Dónde está ahora el ejemplar físico: en su estante o afuera con alguien. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoLibro estado = EstadoLibro.EN_ESTANTE;

    /** Quién lo tiene mientras está afuera (null en el estante). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_tenedor")
    private Usuario tenedor;

    @Column(columnDefinition = "datetime(6)")
    private Instant fueraDesde;

    /** Cambia con cada modificación: detecta ediciones hechas sobre datos viejos. */
    @Version
    @Column(nullable = false)
    private Long version;

    /** Identificador del borrador que generó el alta (idempotencia del POST). */
    @Column(unique = true, length = 64)
    private String clientRequestId;

    /**
     * Quiénes de la casa ya lo leyeron. Lado inverso de Usuario.librosLeidos:
     * se escribe con UsuarioRepository (no cambia la versión del libro).
     */
    @ManyToMany(mappedBy = "librosLeidos")
    @OptimisticLock(excluded = true)
    private List<Usuario> lectores = new ArrayList<>();

    @ManyToMany
    @JoinTable(
        name = "Libro_Autor",
        joinColumns = @JoinColumn(name = "idLibro"),
        inverseJoinColumns = @JoinColumn(name = "idAutor")
    )
    private List<Autor> autores = new ArrayList<>();

    @ManyToMany
    @JoinTable(
        name = "Libro_Genero",
        joinColumns = @JoinColumn(name = "idLibro"),
        inverseJoinColumns = @JoinColumn(name = "idGenero")
    )
    private List<Genero> generos = new ArrayList<>();

    @ManyToMany
    @JoinTable(
        name = "Libro_Editorial",
        joinColumns = @JoinColumn(name = "idLibro"),
        inverseJoinColumns = @JoinColumn(name = "idEditorial")
    )
    private List<Editorial> editoriales = new ArrayList<>();
}
