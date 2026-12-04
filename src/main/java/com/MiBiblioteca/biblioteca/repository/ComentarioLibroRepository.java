package com.MiBiblioteca.biblioteca.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.MiBiblioteca.biblioteca.entity.ComentarioLibro;

public interface ComentarioLibroRepository extends JpaRepository<ComentarioLibro, Long> {

    /** Los comentarios de un libro en el orden en que se escribieron. */
    List<ComentarioLibro> findByLibro_IdLibroOrderByFechaAscIdComentarioAsc(Long idLibro);

    Optional<ComentarioLibro> findByClientRequestId(String clientRequestId);
}
