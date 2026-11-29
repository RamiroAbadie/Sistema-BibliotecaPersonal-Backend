package com.MiBiblioteca.biblioteca.controllers;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.MiBiblioteca.biblioteca.entity.dto.BibliotecaRequest;
import com.MiBiblioteca.biblioteca.entity.dto.BibliotecaResponse;
import com.MiBiblioteca.biblioteca.service.interfaces.BibliotecaService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Muebles físicos y sus estantes (reemplaza a /api/ubicaciones de solo lectura). */
@RestController
@RequestMapping("/api/bibliotecas")
@RequiredArgsConstructor
public class BibliotecaController {

    private final BibliotecaService bibliotecaService;

    @GetMapping
    public List<BibliotecaResponse> getAllBibliotecas() {
        return bibliotecaService.getAllBibliotecas();
    }

    @PostMapping
    public ResponseEntity<BibliotecaResponse> createBiblioteca(@Valid @RequestBody BibliotecaRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(bibliotecaService.createBiblioteca(request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<BibliotecaResponse> updateBiblioteca(@PathVariable Long id, @Valid @RequestBody BibliotecaRequest request) {
        return ResponseEntity.ok(bibliotecaService.updateBiblioteca(id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteBiblioteca(@PathVariable Long id) {
        bibliotecaService.deleteBiblioteca(id);
        return ResponseEntity.noContent().build();
    }
}
