package com.MiBiblioteca.biblioteca.service.interfaces;

import java.util.List;

import com.MiBiblioteca.biblioteca.entity.dto.DevolucionLibroRequest;
import com.MiBiblioteca.biblioteca.entity.dto.LibroRequest;
import com.MiBiblioteca.biblioteca.entity.dto.LibroResponse;
import com.MiBiblioteca.biblioteca.entity.dto.MoverLibroRequest;
import com.MiBiblioteca.biblioteca.entity.dto.OrdenEstanteRequest;
import com.MiBiblioteca.biblioteca.entity.dto.SalidaLibroRequest;

/**
 * Las operaciones que cambian libros reciben el perfil activo (header
 * X-Perfil-Id): es quien queda registrado en el historial.
 */
public interface LibroService {

    List<LibroResponse> getAllLibros();

    LibroResponse getLibroById(Long id);

    /** Crea el libro y, en la misma transacción, los autores/editoriales/géneros/países nuevos. */
    LibroResponse createLibro(LibroRequest request, Long idPerfil);

    /** Si cambia la ubicación sigue las mismas reglas que {@link #moverLibro} y deja el mismo evento. */
    LibroResponse updateLibro(Long id, LibroRequest request, Long idPerfil);

    /** Cambia de estante un libro que está en la biblioteca. */
    LibroResponse moverLibro(Long id, MoverLibroRequest request, Long idPerfil);

    /** «Lo estoy leyendo» o «Fuera del estante»: conserva el estante habitual. */
    LibroResponse sacarLibro(Long id, SalidaLibroRequest request, Long idPerfil);

    /** «Devolver al estante»: al habitual o a otro, que pasa a ser el habitual. */
    LibroResponse devolverLibro(Long id, DevolucionLibroRequest request, Long idPerfil);

    /** «Ya lo leí»: el perfil activo queda como lector (repetirlo no cambia nada). */
    LibroResponse marcarLeido(Long id, Long idPerfil);

    /** Deshace el «Ya lo leí» del perfil activo y borra su evento LEIDO. */
    LibroResponse desmarcarLeido(Long id, Long idPerfil);

    /**
     * Guarda el orden real de los libros de un estante. Los que no están en la
     * lista quedan sin lugar. No deja eventos ni cambia la versión de los libros.
     * Devuelve los libros del estante en el orden en que se muestran.
     */
    List<LibroResponse> ordenarEstante(Long idUbicacion, OrdenEstanteRequest request);

    void deleteLibro(Long id, Long idPerfil);
}
