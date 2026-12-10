package com.MiBiblioteca.biblioteca.entity;

import java.time.Instant;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/**
 * Una foto analizada con la IA y su respuesta (historial acotado, ver V5).
 * No forma parte de la biblioteca: sirve para retomar una carga sin volver a
 * pagar el análisis.
 */
@Getter
@Setter
@Entity
@Table(name = "analisis_foto")
public class AnalisisFoto {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idAnalisisFoto;

    /** SHA-256 (hex) de los bytes de la foto. */
    @Column(nullable = false, unique = true, length = 64)
    private String hashFoto;

    @Column(nullable = false, columnDefinition = "mediumblob")
    private byte[] foto;

    @Column(nullable = false, length = 20)
    private String mime;

    /** DatosFoto en JSON: lo que devolvió la IA, ya saneado. */
    @Column(nullable = false, columnDefinition = "json")
    private String datos;

    @Column(length = 100)
    private String modelo;

    @Column(nullable = false, columnDefinition = "datetime(6)")
    private Instant creado;

    @Column(nullable = false, columnDefinition = "datetime(6)")
    private Instant usado;

    /** El libro que se guardó a partir de este análisis (null = pendiente de cargar). Ver V13. */
    @Column(name = "id_libro")
    private Long idLibro;
}
