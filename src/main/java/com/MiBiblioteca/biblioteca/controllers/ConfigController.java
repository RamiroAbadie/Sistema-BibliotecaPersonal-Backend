package com.MiBiblioteca.biblioteca.controllers;

import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.MiBiblioteca.biblioteca.config.FotoProperties;
import com.MiBiblioteca.biblioteca.service.foto.AnalisisFotoService;

import lombok.RequiredArgsConstructor;

/** Lo que el frontend necesita saber de la configuración del servidor (nunca secretos). */
@RestController
@RequestMapping("/api/config")
@RequiredArgsConstructor
public class ConfigController {

    private final AnalisisFotoService analisisFotoService;
    private final FotoProperties fotoProperties;

    @GetMapping
    public Map<String, Object> getConfig() {
        return Map.of(
                "analisisFotoDisponible", analisisFotoService.disponible(),
                "fotoMaxBytes", fotoProperties.maxSize().toBytes(),
                "historialFotos", fotoProperties.historial());
    }
}
