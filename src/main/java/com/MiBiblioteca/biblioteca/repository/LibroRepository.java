package com.MiBiblioteca.biblioteca.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import com.MiBiblioteca.biblioteca.entity.Libro;

public interface LibroRepository extends JpaRepository<Libro, Long> {

    Optional<Libro> findByClientRequestId(String clientRequestId);

    long countByAutores_IdAutor(Long idAutor);

    long countByEditoriales_IdEditorial(Long idEditorial);

    long countByGeneros_IdGenero(Long idGenero);

    long countByUbicacion_IdUbicacionIn(Collection<Long> idsUbicacion);

    /** [idUbicacion, cantidad] para todos los estantes con al menos un libro. */
    @Query("select l.ubicacion.idUbicacion, count(l) from Libro l group by l.ubicacion.idUbicacion")
    List<Object[]> contarPorUbicacion();

    /** La tabla de leídos no está mapeada desde Libro: se limpia antes de borrar el libro. */
    @Modifying
    @Query(value = "delete from usuario_libro_leido where id_libro = :idLibro", nativeQuery = true)
    void quitarDeLeidos(Long idLibro);
}
