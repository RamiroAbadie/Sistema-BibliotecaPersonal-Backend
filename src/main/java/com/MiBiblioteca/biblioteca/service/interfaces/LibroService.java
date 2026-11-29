package com.MiBiblioteca.biblioteca.service.interfaces;

import java.util.List;

import com.MiBiblioteca.biblioteca.entity.dto.LibroRequest;
import com.MiBiblioteca.biblioteca.entity.dto.LibroResponse;

public interface LibroService {

    List<LibroResponse> getAllLibros();

    LibroResponse getLibroById(Long id);

    /** Crea el libro y, en la misma transacción, los autores/editoriales/géneros/países nuevos. */
    LibroResponse createLibro(LibroRequest request);

    LibroResponse updateLibro(Long id, LibroRequest request);

    LibroResponse moverLibro(Long id, Long ubicacionId);

    void deleteLibro(Long id);
}
