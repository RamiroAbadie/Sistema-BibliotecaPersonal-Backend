package com.MiBiblioteca.biblioteca.controllers;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import com.MiBiblioteca.biblioteca.entity.dto.UsuarioResponse;
import com.MiBiblioteca.biblioteca.service.interfaces.UsuarioService;

import java.util.List;

/**
 * Leídos y deseos de cada perfil. Los perfiles son fijos: salen de la
 * configuración de la instalación (PERFILES, ver PerfilesInicializador), así
 * que no hay alta pública de usuarios.
 */
@RestController
@RequestMapping("/api/usuarios")
@RequiredArgsConstructor
public class UsuarioController {

    private final UsuarioService usuarioService;

    @GetMapping
    public List<UsuarioResponse> getAllUsuarios() {
        return usuarioService.getAllUsuarios();
    }

    @GetMapping("/{id}")
    public UsuarioResponse obtenerPorId(@PathVariable Long id) {
        return usuarioService.obtenerPorId(id);
    }

    @PostMapping("/{id}/leidos/{idLibro}")
    public UsuarioResponse marcarLibroLeido(@PathVariable Long id, @PathVariable Long idLibro) {
        return usuarioService.marcarLibroLeido(id, idLibro);
    }

    @DeleteMapping("/{id}/leidos/{idLibro}")
    public UsuarioResponse quitarLibroLeido(@PathVariable Long id, @PathVariable Long idLibro) {
        return usuarioService.quitarLibroLeido(id, idLibro);
    }
}

