package com.MiBiblioteca.biblioteca.entity;

import java.time.Instant;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/**
 * La etiqueta QR de un libro: si está en la hoja para imprimir y cuándo se
 * imprimió. Se borra con el libro (ON DELETE CASCADE en la base, ver V7).
 */
@Getter
@Setter
@Entity
@Table(name = "etiqueta_libro")
public class EtiquetaLibro {

    @Id
    private Long idLibro;

    @Column(nullable = false)
    private boolean enHoja;

    @Column(columnDefinition = "datetime(6)")
    private Instant agregada;

    @Column(columnDefinition = "datetime(6)")
    private Instant impresa;
}
