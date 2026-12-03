package com.MiBiblioteca.biblioteca.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import com.MiBiblioteca.biblioteca.entity.EventoLibro;

public interface EventoLibroRepository extends JpaRepository<EventoLibro, Long> {

    Optional<EventoLibro> findByClientRequestId(String clientRequestId);

    /** Historial de un libro, del más reciente al más viejo. */
    List<EventoLibro> findByLibro_IdLibroOrderByFechaDescIdEventoDesc(Long idLibro);

    /** Actividad de toda la casa, del más reciente al más viejo. */
    List<EventoLibro> findAllByOrderByFechaDescIdEventoDesc(Pageable pagina);

    Optional<EventoLibro> findFirstByLibro_IdLibroOrderByFechaDescIdEventoDesc(Long idLibro);
}
