package com.MiBiblioteca.biblioteca.entity;

import java.util.ArrayList;
import java.util.List;

import com.MiBiblioteca.biblioteca.enums.TipoLugar;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/**
 * Un lugar de la casa donde se guardan libros: una biblioteca, una mesa, una
 * caja, una pila. Sus partes (estantes, niveles...) son las {@link Ubicacion}.
 */
@Getter
@Setter
@Entity
public class Biblioteca {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idBiblioteca;

    @Column(nullable = false, length = 100)
    private String nombre;

    /** Prefijo de la referencia original (BR1, BPOficina...). Solo informativo. */
    private String codigo;

    @Column(nullable = false)
    private Integer orden;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TipoLugar tipo = TipoLugar.BIBLIOTECA;

    /** #RRGGBB del mueble; null = la madera del tema. */
    @Column(length = 7)
    private String color;

    @OneToMany(mappedBy = "biblioteca", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("estante ASC")
    private List<Ubicacion> estantes = new ArrayList<>();
}
