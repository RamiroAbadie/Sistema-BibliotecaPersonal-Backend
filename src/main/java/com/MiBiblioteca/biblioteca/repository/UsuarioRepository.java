package com.MiBiblioteca.biblioteca.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.MiBiblioteca.biblioteca.entity.Usuario;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {

    /** Los perfiles en el orden del selector (el de la configuración de la instalación). */
    List<Usuario> findAllByOrderByOrdenAscIdUsuarioAsc();
}
