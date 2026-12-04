package com.MiBiblioteca.biblioteca.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import com.MiBiblioteca.biblioteca.entity.EventoLibro;

public interface EventoLibroRepository extends JpaRepository<EventoLibro, Long> {

    Optional<EventoLibro> findByClientRequestId(String clientRequestId);

    /** Historial de un libro, del más reciente al más viejo. */
    List<EventoLibro> findByLibro_IdLibroOrderByFechaDescIdEventoDesc(Long idLibro);

    /** Actividad de toda la casa, del más reciente al más viejo. */
    List<EventoLibro> findAllByOrderByFechaDescIdEventoDesc(Pageable pagina);

    Optional<EventoLibro> findFirstByLibro_IdLibroOrderByFechaDescIdEventoDesc(Long idLibro);

    /**
     * [idUsuario, cantidad] de acciones sobre los ejemplares registradas por
     * cada perfil (sin las de perfiles borrados ni los leídos que anotó).
     */
    @Query("select e.actor.idUsuario, count(e) from EventoLibro e where e.actor is not null"
            + " and e.tipo <> com.MiBiblioteca.biblioteca.enums.TipoEvento.LEIDO group by e.actor.idUsuario")
    List<Object[]> contarPorActor();

    /** [idUsuario, cantidad] de veces que cada perfil sacó un libro para leerlo. */
    @Query("select e.tenedor.idUsuario, count(e) from EventoLibro e where e.tenedor is not null"
            + " and e.tipo = com.MiBiblioteca.biblioteca.enums.TipoEvento.LEYENDO group by e.tenedor.idUsuario")
    List<Object[]> contarLecturasPorTenedor();

    /** Al desmarcar un leído se borra el evento que lo anunciaba. */
    @Modifying
    @Query("delete from EventoLibro e where e.libro.idLibro = :idLibro and e.tenedor.idUsuario = :idLector"
            + " and e.tipo = com.MiBiblioteca.biblioteca.enums.TipoEvento.LEIDO")
    int borrarLeidos(Long idLibro, Long idLector);

    /** [idLibro, tipo, cantidad] para los libros que siguen en el catálogo. */
    @Query("select e.libro.idLibro, e.tipo, count(e) from EventoLibro e where e.libro is not null group by e.libro.idLibro, e.tipo")
    List<Object[]> contarPorLibroYTipo();
}
