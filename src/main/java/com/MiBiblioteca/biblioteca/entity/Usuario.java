package com.MiBiblioteca.biblioteca.entity;

import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
public class Usuario {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idUsuario;

    @Column(nullable = false)
    private String nombre;

    /** Posición en «¿Quién está usando la biblioteca?» (la de la configuración de la instalación). */
    @Column(nullable = false)
    private Integer orden = 0;

    /** Clave del avatar (color + ícono) que se ve en el selector de perfiles. */
    @Column(length = 30)
    private String avatar;

    @ManyToMany
    @JoinTable(
        name = "usuario_libro_leido",
        joinColumns = @JoinColumn(name = "id_usuario"),
        inverseJoinColumns = @JoinColumn(name = "id_libro")
    )
    private List<Libro> librosLeidos = new ArrayList<>();

    @OneToMany(mappedBy = "usuario", cascade = CascadeType.ALL)
    private List<Deseado> listaDeseados = new ArrayList<>();
}
