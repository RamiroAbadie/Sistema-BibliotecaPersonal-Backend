package com.MiBiblioteca.biblioteca.entity;

import java.util.ArrayList;
import java.util.List;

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

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "idUbicacion", nullable = false)
    private Ubicacion ubicacion;

    /** Identificador del borrador que generó el alta (idempotencia del POST). */
    @Column(unique = true, length = 64)
    private String clientRequestId;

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
