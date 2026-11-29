package com.MiBiblioteca.biblioteca.service;

import java.util.List;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.MiBiblioteca.biblioteca.entity.Genero;
import com.MiBiblioteca.biblioteca.entity.dto.GeneroRequest;
import com.MiBiblioteca.biblioteca.entity.dto.GeneroResponse;
import com.MiBiblioteca.biblioteca.exceptions.ConflictException;
import com.MiBiblioteca.biblioteca.exceptions.NotFoundException;
import com.MiBiblioteca.biblioteca.repository.GeneroRepository;
import com.MiBiblioteca.biblioteca.repository.LibroRepository;
import com.MiBiblioteca.biblioteca.service.interfaces.GeneroService;
import com.MiBiblioteca.biblioteca.service.mapper.DtoMapper;
import com.MiBiblioteca.biblioteca.service.mapper.Texto;

import lombok.RequiredArgsConstructor;

@Service
@Transactional
@RequiredArgsConstructor
public class GeneroServiceImpl implements GeneroService {

    private final GeneroRepository generoRepository;
    private final LibroRepository libroRepository;

    @Override
    @Transactional(readOnly = true)
    public List<GeneroResponse> getAllGeneros() {
        return generoRepository.findAll(Sort.by("descripcion")).stream().map(DtoMapper::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public GeneroResponse getGeneroById(Long id) {
        return DtoMapper.toResponse(buscar(id));
    }

    @Override
    public GeneroResponse createGenero(GeneroRequest request) {
        Genero genero = new Genero();
        genero.setDescripcion(Texto.limpiar(request.getDescripcion()));
        return DtoMapper.toResponse(generoRepository.save(genero));
    }

    @Override
    public GeneroResponse updateGenero(Long id, GeneroRequest request) {
        Genero genero = buscar(id);
        genero.setDescripcion(Texto.limpiar(request.getDescripcion()));
        return DtoMapper.toResponse(generoRepository.save(genero));
    }

    @Override
    public void deleteGenero(Long id) {
        Genero genero = buscar(id);
        long libros = libroRepository.countByGeneros_IdGenero(id);
        if (libros > 0) {
            throw new ConflictException("«" + genero.getDescripcion() + "» figura en " + libros
                    + (libros == 1 ? " libro" : " libros") + " y no se puede borrar.");
        }
        generoRepository.delete(genero);
    }

    private Genero buscar(Long id) {
        return generoRepository.findById(id).orElseThrow(() -> new NotFoundException("Género no encontrado"));
    }
}
