package com.MiBiblioteca.biblioteca.service.interfaces;

import java.util.List;

import com.MiBiblioteca.biblioteca.entity.dto.EventoResponse;

public interface EventoLibroService {

    /** Historial de un libro (404 si el libro no existe), del más reciente al más viejo. */
    List<EventoResponse> getEventosDeLibro(Long idLibro);

    /** Lo último que pasó en la casa, del más reciente al más viejo. */
    List<EventoResponse> getActividadReciente(int limite);
}
