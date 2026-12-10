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
import com.MiBiblioteca.biblioteca.entity.dto.FotoEncoladaResponse;
import com.MiBiblioteca.biblioteca.entity.dto.DevolucionLibroRequest;
import com.MiBiblioteca.biblioteca.entity.dto.EventoResponse;
import com.MiBiblioteca.biblioteca.entity.dto.LibroRequest;
import com.MiBiblioteca.biblioteca.entity.dto.LibroResponse;
import com.MiBiblioteca.biblioteca.entity.dto.MoverLibroRequest;
import com.MiBiblioteca.biblioteca.entity.dto.SalidaLibroRequest;
import com.MiBiblioteca.biblioteca.exceptions.PerfilException;
import com.MiBiblioteca.biblioteca.service.foto.AnalisisFotoService;
import com.MiBiblioteca.biblioteca.service.interfaces.EventoLibroService;
import com.MiBiblioteca.biblioteca.service.interfaces.LibroService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * Las operaciones que cambian un libro registran quién las hizo: llevan el
 * perfil activo en el header X-Perfil-Id (sin él: 400 PERFIL_REQUERIDO; si ese
 * perfil ya no existe: 409 PERFIL_INEXISTENTE).
 */
@RestController
@RequestMapping("/api/libros")
@RequiredArgsConstructor
public class LibroController {

    private static final String PERFIL = PerfilException.HEADER;

    private final LibroService libroService;
    private final EventoLibroService eventoLibroService;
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
    public ResponseEntity<LibroResponse> createLibro(@Valid @RequestBody LibroRequest request,
                                                     @RequestHeader(value = PERFIL, required = false) Long idPerfil) {
        return ResponseEntity.status(HttpStatus.CREATED).body(libroService.createLibro(request, idPerfil));
    }

    /** Reemplazo completo (mismo contrato que el POST). Para cambiar solo el estante usar PATCH /ubicacion. */
    @PutMapping("/{id}")
    public ResponseEntity<LibroResponse> updateLibro(@PathVariable Long id, @Valid @RequestBody LibroRequest request,
                                                     @RequestHeader(value = PERFIL, required = false) Long idPerfil) {
        return ResponseEntity.ok(libroService.updateLibro(id, request, idPerfil));
    }

    /** Mover de estante un libro que está en la biblioteca (afuera: 409, se usa la devolución). */
    @PatchMapping("/{id}/ubicacion")
    public ResponseEntity<LibroResponse> moverLibro(@PathVariable Long id, @Valid @RequestBody MoverLibroRequest request,
                                                    @RequestHeader(value = PERFIL, required = false) Long idPerfil) {
        return ResponseEntity.ok(libroService.moverLibro(id, request, idPerfil));
    }

    /** «Lo estoy leyendo» (modo LEYENDO) o «Fuera del estante» (FUERA). Si ya lo tiene otra persona: 409. */
    @PostMapping("/{id}/salida")
    public ResponseEntity<LibroResponse> sacarLibro(@PathVariable Long id, @Valid @RequestBody SalidaLibroRequest request,
                                                    @RequestHeader(value = PERFIL, required = false) Long idPerfil) {
        return ResponseEntity.ok(libroService.sacarLibro(id, request, idPerfil));
    }

    /**
     * «Devolver al estante»: sin ubicacionId, al habitual. Con terminado, quien
     * lo tenía queda anotado como lector. Si ya estaba en el estante: 409.
     */
    @PostMapping("/{id}/devolucion")
    public ResponseEntity<LibroResponse> devolverLibro(@PathVariable Long id, @Valid @RequestBody DevolucionLibroRequest request,
                                                       @RequestHeader(value = PERFIL, required = false) Long idPerfil) {
        return ResponseEntity.ok(libroService.devolverLibro(id, request, idPerfil));
    }

    /** «Ya lo leí» del perfil activo: lo ve toda la casa (lectores del libro y actividad). */
    @PutMapping("/{id}/leido")
    public LibroResponse marcarLeido(@PathVariable Long id,
                                     @RequestHeader(value = PERFIL, required = false) Long idPerfil) {
        return libroService.marcarLeido(id, idPerfil);
    }

    @DeleteMapping("/{id}/leido")
    public LibroResponse desmarcarLeido(@PathVariable Long id,
                                        @RequestHeader(value = PERFIL, required = false) Long idPerfil) {
        return libroService.desmarcarLeido(id, idPerfil);
    }

    /** Historial del libro, del más reciente al más viejo. */
    @GetMapping("/{id}/eventos")
    public List<EventoResponse> getEventosDeLibro(@PathVariable Long id) {
        return eventoLibroService.getEventosDeLibro(id);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteLibro(@PathVariable Long id,
                                            @RequestHeader(value = PERFIL, required = false) Long idPerfil) {
        libroService.deleteLibro(id, idPerfil);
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

    /**
     * Suma una foto a la cola de análisis y responde enseguida (202): para
     * cargar varios libros seguidos. El resultado aparece en el historial.
     */
    @PostMapping(path = "/analisis-foto/cola", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<FotoEncoladaResponse> encolarFoto(@RequestPart("foto") MultipartFile foto) {
        return ResponseEntity.accepted().body(analisisFotoService.encolar(foto));
    }

    @PostMapping("/analisis-foto/fallidos/{id}/reintentar")
    public ResponseEntity<FotoEncoladaResponse> reintentarFallido(@PathVariable String id) {
        return ResponseEntity.accepted().body(analisisFotoService.reintentarFallido(id));
    }

    @GetMapping("/analisis-foto/fallidos/{id}/foto")
    public ResponseEntity<byte[]> fotoFallida(@PathVariable String id) {
        AnalisisFotoService.Fallido f = analisisFotoService.fallido(id);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(f.mime()))
                .cacheControl(CacheControl.maxAge(Duration.ofDays(1)).cachePrivate())
                .body(f.foto());
    }

    @DeleteMapping("/analisis-foto/fallidos/{id}")
    public ResponseEntity<Void> descartarFallido(@PathVariable String id) {
        analisisFotoService.descartarFallido(id);
        return ResponseEntity.noContent().build();
    }

    /**
     * Historial de análisis (sin las fotos): primero los pendientes de cargar,
     * cuántos siguen en curso o en la cola, y los que fallaron.
     */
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
