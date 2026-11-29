package com.MiBiblioteca.biblioteca.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.MiBiblioteca.biblioteca.entity.Genero;

public interface GeneroRepository extends JpaRepository<Genero, Long> {
}
