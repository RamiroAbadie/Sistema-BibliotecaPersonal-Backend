package com.MiBiblioteca.biblioteca.service.interfaces;

import java.util.List;

import com.MiBiblioteca.biblioteca.entity.dto.ComentarioRequest;
import com.MiBiblioteca.biblioteca.entity.dto.ComentarioResponse;

/** Comentarios de un libro: los lee cualquiera; cada perfil edita y borra solo los suyos. */
public interface ComentarioService {

    List<ComentarioResponse> listar(Long idLibro);

    ComentarioResponse crear(Long idLibro, ComentarioRequest request, Long idPerfil);

    ComentarioResponse editar(Long idLibro, Long idComentario, ComentarioRequest request, Long idPerfil);

    void borrar(Long idLibro, Long idComentario, Long idPerfil);
}
