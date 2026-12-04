package com.MiBiblioteca.biblioteca.controllers;

import org.springframework.web.bind.annotation.*;

import com.MiBiblioteca.biblioteca.entity.dto.EstadisticasResponse;
import com.MiBiblioteca.biblioteca.service.interfaces.EstadisticasService;

import lombok.RequiredArgsConstructor;

/** Números de toda la casa: cualquier perfil ve también los de los demás. */
@RestController
@RequestMapping("/api/estadisticas")
@RequiredArgsConstructor
public class EstadisticasController {

    private final EstadisticasService estadisticasService;

    @GetMapping
    public EstadisticasResponse getEstadisticas() {
        return estadisticasService.getEstadisticas();
    }
}
