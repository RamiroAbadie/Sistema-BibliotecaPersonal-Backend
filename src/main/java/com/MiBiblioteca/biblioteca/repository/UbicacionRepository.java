package com.MiBiblioteca.biblioteca.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.MiBiblioteca.biblioteca.entity.Ubicacion;

public interface UbicacionRepository extends JpaRepository<Ubicacion, Long> {
}
