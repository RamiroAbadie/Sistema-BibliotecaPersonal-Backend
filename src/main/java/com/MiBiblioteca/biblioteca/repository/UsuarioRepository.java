package com.MiBiblioteca.biblioteca.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import com.MiBiblioteca.biblioteca.entity.Usuario;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {

    /** Los perfiles en el orden del selector (el de la configuración de la instalación). */
    List<Usuario> findAllByOrderByOrdenAscIdUsuarioAsc();

    /** Todos los pares [idUsuario, idLibro] de libros leídos, sin cargar las colecciones. */
    @Query(value = "select id_usuario, id_libro from usuario_libro_leido", nativeQuery = true)
    List<Object[]> paresLeidos();

    /** Anota el libro como leído por el perfil (si ya estaba, no hace nada). */
    @Modifying
    @Query(value = "insert ignore into usuario_libro_leido (id_usuario, id_libro) values (:idUsuario, :idLibro)", nativeQuery = true)
    int marcarLeido(Long idUsuario, Long idLibro);

    @Modifying
    @Query(value = "delete from usuario_libro_leido where id_usuario = :idUsuario and id_libro = :idLibro", nativeQuery = true)
    int desmarcarLeido(Long idUsuario, Long idLibro);
}
