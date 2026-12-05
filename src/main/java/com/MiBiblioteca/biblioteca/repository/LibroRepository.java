package com.MiBiblioteca.biblioteca.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.LockModeType;

import com.MiBiblioteca.biblioteca.entity.Libro;

public interface LibroRepository extends JpaRepository<Libro, Long> {

    Optional<Libro> findByClientRequestId(String clientRequestId);

    long countByAutores_IdAutor(Long idAutor);

    long countByEditoriales_IdEditorial(Long idEditorial);

    long countByGeneros_IdGenero(Long idGenero);

    /**
     * [idUbicacion, estado, cantidad] para todos los estantes con al menos un
     * libro. Los que están afuera se cuentan en su estante habitual.
     */
    @Query("select l.ubicacion.idUbicacion, l.estado, count(l) from Libro l group by l.ubicacion.idUbicacion, l.estado")
    List<Object[]> contarPorUbicacionYEstado();

    /**
     * Lee el libro bloqueando su fila hasta el fin de la transacción
     * (SELECT … FOR UPDATE): dos salidas, devoluciones o mudanzas del mismo
     * ejemplar se ejecutan de a una y la segunda ve el resultado de la primera.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select l from Libro l where l.idLibro = :idLibro")
    Optional<Libro> bloquear(Long idLibro);

    /** Los libros de un estante (también los que están afuera), con sus filas bloqueadas: para ordenarlo. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select l from Libro l where l.ubicacion.idUbicacion = :idUbicacion")
    List<Libro> bloquearEstante(Long idUbicacion);

    /** El que sigue en el orden del estante (para pasarle el espacio de una tanda). */
    Optional<Libro> findFirstByUbicacion_IdUbicacionAndPosicionGreaterThanOrderByPosicionAsc(Long idUbicacion, Integer posicion);

    /** La tabla de leídos no está mapeada desde Libro: se limpia antes de borrar el libro. */
    @Modifying
    @Query(value = "delete from usuario_libro_leido where id_libro = :idLibro", nativeQuery = true)
    void quitarDeLeidos(Long idLibro);
}
