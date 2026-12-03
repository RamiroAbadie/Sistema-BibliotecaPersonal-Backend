package com.MiBiblioteca.biblioteca.controllers;

import java.util.List;

import org.springframework.web.bind.annotation.*;

import com.MiBiblioteca.biblioteca.entity.dto.EtiquetaResponse;
import com.MiBiblioteca.biblioteca.entity.dto.EtiquetasRequest;
import com.MiBiblioteca.biblioteca.entity.dto.SelloRequest;
import com.MiBiblioteca.biblioteca.entity.dto.SelloResponse;
import com.MiBiblioteca.biblioteca.service.interfaces.EtiquetaService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * Etiquetas QR para pegar en los libros: el sello de la biblioteca (lo que
 * firma cada etiqueta) y la hoja de etiquetas que se va juntando para
 * imprimir. El QR se dibuja en el frontend.
 */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class EtiquetaController {

    private final EtiquetaService etiquetaService;

    @GetMapping("/sello")
    public SelloResponse getSello() {
        return etiquetaService.getSello();
    }

    @PutMapping("/sello")
    public SelloResponse guardarSello(@Valid @RequestBody SelloRequest request) {
        return etiquetaService.guardarSello(request);
    }

    @GetMapping("/etiquetas")
    public List<EtiquetaResponse> getEtiquetas() {
        return etiquetaService.getEtiquetas();
    }

    @PostMapping("/etiquetas/hoja")
    public List<EtiquetaResponse> agregarAHoja(@Valid @RequestBody EtiquetasRequest request) {
        return etiquetaService.agregarAHoja(request.getIds());
    }

    @DeleteMapping("/etiquetas/hoja/{idLibro}")
    public List<EtiquetaResponse> quitarDeHoja(@PathVariable Long idLibro) {
        return etiquetaService.quitarDeHoja(idLibro);
    }

    @PostMapping("/etiquetas/impresas")
    public List<EtiquetaResponse> marcarImpresas(@Valid @RequestBody EtiquetasRequest request) {
        return etiquetaService.marcarImpresas(request.getIds());
    }
}
