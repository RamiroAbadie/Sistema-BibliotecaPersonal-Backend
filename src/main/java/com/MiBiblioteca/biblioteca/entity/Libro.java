package com.MiBiblioteca.biblioteca.entity;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.hibernate.annotations.OptimisticLock;

import com.MiBiblioteca.biblioteca.enums.EstadoLibro;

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

    /**
     * Estante habitual: donde va el libro. Se conserva mientras está afuera
     * para poder devolverlo (ver {@link #estado}).
     */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "idUbicacion", nullable = false)
    private Ubicacion ubicacion;

    /**
     * Lugar dentro del estante habitual, de izquierda a derecha (en una mesa o
     * una pila, de abajo hacia arriba); null = sin lugar. Solo importa el orden
     * entre los libros del estante. Ordenar no cambia la versión del libro: no
     * choca con una edición abierta en otro lado.
     */
    @OptimisticLock(excluded = true)
    private Integer posicion;

    /**
     * Hay un espacio vacío antes de este libro en el estante: empieza una
     * tanda. Solo con lugar y si no es el primero. Tampoco cambia la versión.
     */
    @OptimisticLock(excluded = true)
    @Column(nullable = false)
    private boolean espacioAntes;

    /** Dónde está ahora el ejemplar físico: en su estante o afuera con alguien. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoLibro estado = EstadoLibro.EN_ESTANTE;

    /** Quién lo tiene mientras está afuera (null en el estante). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_tenedor")
    private Usuario tenedor;

    @Column(columnDefinition = "datetime(6)")
    private Instant fueraDesde;

    /** Cambia con cada modificación: detecta ediciones hechas sobre datos viejos. */
    @Version
    @Column(nullable = false)
    private Long version;

    /** Identificador del borrador que generó el alta (idempotencia del POST). */
    @Column(unique = true, length = 64)
    private String clientRequestId;

    /**
     * Quiénes de la casa ya lo leyeron. Lado inverso de Usuario.librosLeidos:
     * se escribe con UsuarioRepository (no cambia la versión del libro).
     */
    @ManyToMany(mappedBy = "librosLeidos")
    @OptimisticLock(excluded = true)
    private List<Usuario> lectores = new ArrayList<>();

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

    /** Cambia el estante habitual: en uno distinto, el libro todavía no tiene lugar. */
    public void cambiarDeEstante(Ubicacion destino) {
        if (ubicacion == null || !ubicacion.getIdUbicacion().equals(destino.getIdUbicacion())) {
            posicion = null;
            espacioAntes = false;
        }
        ubicacion = destino;
    }
}
