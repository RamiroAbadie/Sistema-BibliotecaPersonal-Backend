package com.MiBiblioteca.biblioteca.controllers;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import com.MiBiblioteca.biblioteca.entity.dto.BorradorLibroResponse;
import com.MiBiblioteca.biblioteca.entity.dto.LibroRequest;
import com.MiBiblioteca.biblioteca.entity.dto.LibroResponse;
import com.MiBiblioteca.biblioteca.entity.dto.MoverLibroRequest;
import com.MiBiblioteca.biblioteca.service.foto.AnalisisFotoService;
import com.MiBiblioteca.biblioteca.service.interfaces.LibroService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/libros")
@RequiredArgsConstructor
public class LibroController {

    private final LibroService libroService;
    private final AnalisisFotoService analisisFotoService;

    @GetMapping
    public List<LibroResponse> getAllLibros() {
        return libroService.getAllLibros();
    }

    @GetMapping("/{id}")
    public ResponseEntity<LibroResponse> getLibroById(@PathVariable Long id) {
        return ResponseEntity.ok(libroService.getLibroById(id));
    }

    @PostMapping
    public ResponseEntity<LibroResponse> createLibro(@Valid @RequestBody LibroRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(libroService.createLibro(request));
    }

    /** Reemplazo completo (mismo contrato que el POST). Para cambiar solo el estante usar PATCH /ubicacion. */
    @PutMapping("/{id}")
    public ResponseEntity<LibroResponse> updateLibro(@PathVariable Long id, @Valid @RequestBody LibroRequest request) {
        return ResponseEntity.ok(libroService.updateLibro(id, request));
    }

    @PatchMapping("/{id}/ubicacion")
    public ResponseEntity<LibroResponse> moverLibro(@PathVariable Long id, @Valid @RequestBody MoverLibroRequest request) {
        return ResponseEntity.ok(libroService.moverLibro(id, request.getUbicacionId()));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteLibro(@PathVariable Long id) {
        libroService.deleteLibro(id);
        return ResponseEntity.noContent().build();
    }

    /** Analiza una foto y devuelve un borrador. No escribe nada en la base. */
    @PostMapping(path = "/analisis-foto", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<BorradorLibroResponse> analizarFoto(@RequestPart("foto") MultipartFile foto) {
        return ResponseEntity.ok(analisisFotoService.analizar(foto));
    }
}
