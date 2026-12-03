package com.MiBiblioteca.biblioteca.entity;

import com.MiBiblioteca.biblioteca.enums.Sexo;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
public class Autor {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idAutor;

    @Column(nullable = false)
    private String nombre;

    /**
     * Nullable en la base por datos viejos (el antiguo autor comodín «Sin autor»,
     * que V4 reemplazó por LibroRequest.sinAutor). Por API es obligatorio
     * (AutorRequest y altas desde el formulario de libro).
     */
    @Enumerated(EnumType.STRING)
    private Sexo sexo;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "idPais", nullable = false)
    private Pais pais;
}
