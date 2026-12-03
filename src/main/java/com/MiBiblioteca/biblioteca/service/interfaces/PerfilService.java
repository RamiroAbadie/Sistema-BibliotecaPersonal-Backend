package com.MiBiblioteca.biblioteca.service.interfaces;

import java.util.List;

import com.MiBiblioteca.biblioteca.entity.Usuario;
import com.MiBiblioteca.biblioteca.entity.dto.PerfilResponse;

public interface PerfilService {

    /** Los perfiles de la casa, en el orden del selector. */
    List<PerfilResponse> getAllPerfiles();

    PerfilResponse getPerfilById(Long id);

    /**
     * El perfil que hace una operación que registra actividad (header
     * X-Perfil-Id). Lanza PerfilException si falta o si ya no existe.
     */
    Usuario requerirPerfilActivo(Long idPerfil);
}
