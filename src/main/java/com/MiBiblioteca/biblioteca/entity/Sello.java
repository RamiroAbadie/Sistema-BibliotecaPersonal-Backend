package com.MiBiblioteca.biblioteca.entity;

import java.time.Instant;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/**
 * El sello de la biblioteca (ex libris): lo que firma cada etiqueta QR. Una
 * sola fila para toda la casa (ver V7).
 */
@Getter
@Setter
@Entity
@Table(name = "sello_biblioteca")
public class Sello {

    public static final byte ID = 1;

    @Id
    @Column(columnDefinition = "tinyint")
    private Byte idSello = ID;

    @Column(nullable = false, length = 60)
    private String nombre;

    @Column(length = 30)
    private String lema;

    /** Clave del logo del centro del QR (la lista vive en el frontend). */
    @Column(nullable = false, length = 30)
    private String logo;

    /** Para el logo «iniciales»: un monograma de 1 a 3 letras. */
    @Column(length = 3)
    private String iniciales;

    /** Clave del color de tinta (siempre oscuro sobre blanco, ver el frontend). */
    @Column(nullable = false, length = 30)
    private String tinta;

    /** Dirección base que va dentro del QR (http://IP-de-la-compu:8080). Vacía = la del navegador. */
    @Column(length = 200)
    private String direccion;

    @Column(nullable = false, columnDefinition = "datetime(6)")
    private Instant actualizado;
}
