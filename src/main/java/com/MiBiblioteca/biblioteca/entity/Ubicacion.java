package com.MiBiblioteca.biblioteca.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/** Un estante concreto de una biblioteca. El estante 1 es el de más abajo. */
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
}
