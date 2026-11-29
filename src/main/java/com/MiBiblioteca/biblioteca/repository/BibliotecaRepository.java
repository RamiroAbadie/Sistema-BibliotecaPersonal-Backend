package com.MiBiblioteca.biblioteca.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.MiBiblioteca.biblioteca.entity.Biblioteca;

public interface BibliotecaRepository extends JpaRepository<Biblioteca, Long> {

    List<Biblioteca> findAllByOrderByOrdenAscIdBibliotecaAsc();

    @Query("select coalesce(max(b.orden), 0) from Biblioteca b")
    int maxOrden();
}
