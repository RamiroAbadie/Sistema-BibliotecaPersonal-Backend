package com.MiBiblioteca.biblioteca.controllers;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.MiBiblioteca.biblioteca.entity.dto.ComentarioRequest;
import com.MiBiblioteca.biblioteca.entity.dto.ComentarioResponse;
import com.MiBiblioteca.biblioteca.exceptions.PerfilException;
import com.MiBiblioteca.biblioteca.service.interfaces.ComentarioService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * Comentarios de un libro para el resto de la casa. Los lee cualquiera;
 * escribir, editar y borrar llevan el perfil activo (X-Perfil-Id), y cada
 * perfil edita o borra solo los suyos (si no: 403 NO_PERMITIDO).
 */
@RestController
@RequestMapping("/api/libros/{idLibro}/comentarios")
@RequiredArgsConstructor
public class ComentarioController {

    private static final String PERFIL = PerfilException.HEADER;

    private final ComentarioService comentarioService;

    @GetMapping
    public List<ComentarioResponse> listar(@PathVariable Long idLibro) {
        return comentarioService.listar(idLibro);
    }

    @PostMapping
    public ResponseEntity<ComentarioResponse> crear(@PathVariable Long idLibro, @Valid @RequestBody ComentarioRequest request,
                                                    @RequestHeader(value = PERFIL, required = false) Long idPerfil) {
        return ResponseEntity.status(HttpStatus.CREATED).body(comentarioService.crear(idLibro, request, idPerfil));
    }

    @PutMapping("/{idComentario}")
    public ComentarioResponse editar(@PathVariable Long idLibro, @PathVariable Long idComentario,
                                     @Valid @RequestBody ComentarioRequest request,
                                     @RequestHeader(value = PERFIL, required = false) Long idPerfil) {
        return comentarioService.editar(idLibro, idComentario, request, idPerfil);
    }

    @DeleteMapping("/{idComentario}")
    public ResponseEntity<Void> borrar(@PathVariable Long idLibro, @PathVariable Long idComentario,
                                       @RequestHeader(value = PERFIL, required = false) Long idPerfil) {
        comentarioService.borrar(idLibro, idComentario, idPerfil);
        return ResponseEntity.noContent().build();
    }
}
