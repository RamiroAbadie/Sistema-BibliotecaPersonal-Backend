package com.MiBiblioteca.biblioteca.service;

import java.util.List;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.MiBiblioteca.biblioteca.entity.dto.EventoResponse;
import com.MiBiblioteca.biblioteca.exceptions.NotFoundException;
import com.MiBiblioteca.biblioteca.repository.EventoLibroRepository;
import com.MiBiblioteca.biblioteca.repository.LibroRepository;
import com.MiBiblioteca.biblioteca.service.interfaces.EventoLibroService;
import com.MiBiblioteca.biblioteca.service.mapper.DtoMapper;

import lombok.RequiredArgsConstructor;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class EventoLibroServiceImpl implements EventoLibroService {

    public static final int MAX_LIMITE = 200;

    private final EventoLibroRepository eventoRepository;
    private final LibroRepository libroRepository;

    @Override
    public List<EventoResponse> getEventosDeLibro(Long idLibro) {
        if (!libroRepository.existsById(idLibro)) throw new NotFoundException("Libro no encontrado");
        return eventoRepository.findByLibro_IdLibroOrderByFechaDescIdEventoDesc(idLibro).stream()
                .map(DtoMapper::toResponse).toList();
    }

    @Override
    public List<EventoResponse> getActividadReciente(int limite) {
        int n = Math.max(1, Math.min(limite, MAX_LIMITE));
        return eventoRepository.findAllByOrderByFechaDescIdEventoDesc(PageRequest.of(0, n)).stream()
                .map(DtoMapper::toResponse).toList();
    }
}
