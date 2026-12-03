package com.MiBiblioteca.biblioteca.controllers;

import java.util.List;

import org.springframework.web.bind.annotation.*;

import com.MiBiblioteca.biblioteca.entity.dto.PerfilResponse;
import com.MiBiblioteca.biblioteca.service.interfaces.PerfilService;

import lombok.RequiredArgsConstructor;

/** «¿Quién está usando la biblioteca?»: solo lectura, los perfiles salen de la configuración (PERFILES). */
@RestController
@RequestMapping("/api/perfiles")
@RequiredArgsConstructor
public class PerfilController {

    private final PerfilService perfilService;

    @GetMapping
    public List<PerfilResponse> getAllPerfiles() {
        return perfilService.getAllPerfiles();
    }

    @GetMapping("/{id}")
    public PerfilResponse getPerfilById(@PathVariable Long id) {
        return perfilService.getPerfilById(id);
    }
}
