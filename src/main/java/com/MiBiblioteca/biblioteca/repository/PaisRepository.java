package com.MiBiblioteca.biblioteca.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.MiBiblioteca.biblioteca.entity.Pais;

public interface PaisRepository extends JpaRepository<Pais, Long> {
}
