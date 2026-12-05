package com.MiBiblioteca.biblioteca.controllers;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.MiBiblioteca.biblioteca.entity.dto.BibliotecaRequest;
import com.MiBiblioteca.biblioteca.entity.dto.BibliotecaResponse;
import com.MiBiblioteca.biblioteca.entity.dto.LibroResponse;
import com.MiBiblioteca.biblioteca.entity.dto.OrdenEstanteRequest;
import com.MiBiblioteca.biblioteca.service.interfaces.BibliotecaService;
import com.MiBiblioteca.biblioteca.service.interfaces.LibroService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Muebles físicos y sus estantes (reemplaza a /api/ubicaciones de solo lectura). */
@RestController
@RequestMapping("/api/bibliotecas")
@RequiredArgsConstructor
public class BibliotecaController {

    private final BibliotecaService bibliotecaService;
    private final LibroService libroService;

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

    /**
     * El orden real de los libros en un estante (opcional: los que no están en
     * la lista quedan sin lugar). Devuelve sus libros en el orden en que se muestran.
     */
    @PutMapping("/estantes/{idUbicacion}/orden")
    public List<LibroResponse> ordenarEstante(@PathVariable Long idUbicacion, @Valid @RequestBody OrdenEstanteRequest request) {
        return libroService.ordenarEstante(idUbicacion, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteBiblioteca(@PathVariable Long id) {
        bibliotecaService.deleteBiblioteca(id);
        return ResponseEntity.noContent().build();
    }
}
