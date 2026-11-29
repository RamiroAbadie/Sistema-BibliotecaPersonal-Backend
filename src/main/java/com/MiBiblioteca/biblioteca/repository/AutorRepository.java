package com.MiBiblioteca.biblioteca.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.MiBiblioteca.biblioteca.entity.Autor;

public interface AutorRepository extends JpaRepository<Autor, Long> {

    long countByPais_IdPais(Long idPais);
}
