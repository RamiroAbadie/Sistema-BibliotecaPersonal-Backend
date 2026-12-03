package com.MiBiblioteca.biblioteca.controllers;

import java.time.Duration;
import java.util.List;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import com.MiBiblioteca.biblioteca.entity.AnalisisFoto;
import com.MiBiblioteca.biblioteca.entity.dto.HistorialAnalisisResponse;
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

    /**
     * Analiza una foto y devuelve un borrador. No crea libros: solo guarda la
     * foto y la respuesta en el historial de análisis. Si esa misma foto ya
     * estaba analizada no llama a la IA, salvo con {@code forzar=true}.
     */
    @PostMapping(path = "/analisis-foto", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<BorradorLibroResponse> analizarFoto(@RequestPart("foto") MultipartFile foto,
                                                              @RequestParam(defaultValue = "false") boolean forzar) {
        return ResponseEntity.ok(analisisFotoService.analizar(foto, forzar));
    }

    /** Historial de análisis, del más reciente al más viejo (sin las fotos), y cuántos siguen en curso. */
    @GetMapping("/analisis-foto")
    public HistorialAnalisisResponse analisisRecientes() {
        return analisisFotoService.recientes();
    }

    /** Retoma un análisis del historial: el borrador, sin volver a llamar a la IA. */
    @GetMapping("/analisis-foto/{id}")
    public BorradorLibroResponse retomarAnalisis(@PathVariable Long id) {
        return analisisFotoService.retomar(id);
    }

    @GetMapping("/analisis-foto/{id}/foto")
    public ResponseEntity<byte[]> fotoAnalizada(@PathVariable Long id) {
        AnalisisFoto a = analisisFotoService.foto(id);
        // Un ID siempre corresponde a la misma foto: el navegador la puede guardar
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(a.getMime()))
                .cacheControl(CacheControl.maxAge(Duration.ofDays(7)).cachePrivate())
                .body(a.getFoto());
    }

    @DeleteMapping("/analisis-foto/{id}")
    public ResponseEntity<Void> borrarAnalisis(@PathVariable Long id) {
        analisisFotoService.borrar(id);
        return ResponseEntity.noContent().build();
    }
}
