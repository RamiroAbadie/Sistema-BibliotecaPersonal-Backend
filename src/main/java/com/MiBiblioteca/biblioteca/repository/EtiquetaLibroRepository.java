package com.MiBiblioteca.biblioteca.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.MiBiblioteca.biblioteca.entity.EtiquetaLibro;

public interface EtiquetaLibroRepository extends JpaRepository<EtiquetaLibro, Long> {

    /** En la hoja, en el orden en que se agregaron (así salen impresas). */
    List<EtiquetaLibro> findAllByOrderByAgregadaAscIdLibroAsc();
}
