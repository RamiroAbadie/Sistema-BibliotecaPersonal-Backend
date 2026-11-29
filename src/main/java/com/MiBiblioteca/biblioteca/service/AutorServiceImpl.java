package com.MiBiblioteca.biblioteca.service;

import java.util.List;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.MiBiblioteca.biblioteca.entity.Autor;
import com.MiBiblioteca.biblioteca.entity.Pais;
import com.MiBiblioteca.biblioteca.entity.dto.AutorRequest;
import com.MiBiblioteca.biblioteca.entity.dto.AutorResponse;
import com.MiBiblioteca.biblioteca.exceptions.ConflictException;
import com.MiBiblioteca.biblioteca.exceptions.NotFoundException;
import com.MiBiblioteca.biblioteca.repository.AutorRepository;
import com.MiBiblioteca.biblioteca.repository.LibroRepository;
import com.MiBiblioteca.biblioteca.repository.PaisRepository;
import com.MiBiblioteca.biblioteca.service.interfaces.AutorService;
import com.MiBiblioteca.biblioteca.service.mapper.DtoMapper;
import com.MiBiblioteca.biblioteca.service.mapper.Texto;

import lombok.RequiredArgsConstructor;

@Service
@Transactional
@RequiredArgsConstructor
public class AutorServiceImpl implements AutorService {

    private final AutorRepository autorRepository;
    private final PaisRepository paisRepository;
    private final LibroRepository libroRepository;

    @Override
    @Transactional(readOnly = true)
    public List<AutorResponse> getAllAutores() {
        return autorRepository.findAll(Sort.by("nombre")).stream().map(DtoMapper::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public AutorResponse getAutorById(Long id) {
        return DtoMapper.toResponse(buscar(id));
    }

    @Override
    public AutorResponse createAutor(AutorRequest request) {
        Autor autor = new Autor();
        aplicar(autor, request);
        return DtoMapper.toResponse(autorRepository.save(autor));
    }

    @Override
    public AutorResponse updateAutor(Long id, AutorRequest request) {
        Autor autor = buscar(id);
        aplicar(autor, request);
        return DtoMapper.toResponse(autorRepository.save(autor));
    }

    @Override
    public void deleteAutor(Long id) {
        Autor autor = buscar(id);
        long libros = libroRepository.countByAutores_IdAutor(id);
        if (libros > 0) {
            throw new ConflictException("«" + autor.getNombre() + "» figura en " + libros
                    + (libros == 1 ? " libro" : " libros") + " y no se puede borrar.");
        }
        autorRepository.delete(autor);
    }

    private void aplicar(Autor autor, AutorRequest request) {
        autor.setNombre(Texto.limpiar(request.getNombre()));
        autor.setSexo(request.getSexo());
        Pais pais = paisRepository.findById(request.getPaisId())
                .orElseThrow(() -> new NotFoundException("País no encontrado"));
        autor.setPais(pais);
    }

    private Autor buscar(Long id) {
        return autorRepository.findById(id).orElseThrow(() -> new NotFoundException("Autor no encontrado"));
    }
}
