package com.MiBiblioteca.biblioteca.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
public class Deseado {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idDeseado;

    @Column(nullable = false)
    private String titulo;

    private String autor; // Opcional: texto libre, puede no estar catalogado

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_usuario")
    private Usuario usuario;
}
