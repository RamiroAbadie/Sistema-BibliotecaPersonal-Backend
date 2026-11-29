package com.MiBiblioteca.biblioteca.entity;

import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/** Un mueble físico de la casa (biblioteca, estantería). Sus estantes son las {@link Ubicacion}. */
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

    @OneToMany(mappedBy = "biblioteca", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("estante ASC")
    private List<Ubicacion> estantes = new ArrayList<>();
}
