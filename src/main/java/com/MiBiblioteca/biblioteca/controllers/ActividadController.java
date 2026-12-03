package com.MiBiblioteca.biblioteca.controllers;

import java.util.List;

import org.springframework.web.bind.annotation.*;

import com.MiBiblioteca.biblioteca.entity.dto.EventoResponse;
import com.MiBiblioteca.biblioteca.service.interfaces.EventoLibroService;

import lombok.RequiredArgsConstructor;

/** Actividad reciente de toda la casa: la puede consultar cualquier perfil. */
@RestController
@RequestMapping("/api/actividad")
@RequiredArgsConstructor
public class ActividadController {

    private final EventoLibroService eventoLibroService;

    @GetMapping
    public List<EventoResponse> getActividadReciente(@RequestParam(defaultValue = "60") int limite) {
        return eventoLibroService.getActividadReciente(limite);
    }
}
