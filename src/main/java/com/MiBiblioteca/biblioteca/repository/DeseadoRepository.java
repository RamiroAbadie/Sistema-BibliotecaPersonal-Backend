package com.MiBiblioteca.biblioteca.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.MiBiblioteca.biblioteca.entity.Deseado;

public interface DeseadoRepository extends JpaRepository<Deseado, Long> {

    /** [idUsuario, cantidad] de cada perfil con al menos un deseado. */
    @Query("select d.usuario.idUsuario, count(d) from Deseado d where d.usuario is not null group by d.usuario.idUsuario")
    List<Object[]> contarPorUsuario();
}
