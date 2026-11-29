package com.MiBiblioteca.biblioteca.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.MiBiblioteca.biblioteca.entity.Editorial;

public interface EditorialRepository extends JpaRepository<Editorial, Long> {

    long countByPais_IdPais(Long idPais);
}
