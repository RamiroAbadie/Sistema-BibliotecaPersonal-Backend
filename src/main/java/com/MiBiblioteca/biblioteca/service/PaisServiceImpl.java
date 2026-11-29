package com.MiBiblioteca.biblioteca.service;

import java.util.List;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.MiBiblioteca.biblioteca.entity.Pais;
import com.MiBiblioteca.biblioteca.entity.dto.PaisRequest;
import com.MiBiblioteca.biblioteca.entity.dto.PaisResponse;
import com.MiBiblioteca.biblioteca.exceptions.ConflictException;
import com.MiBiblioteca.biblioteca.exceptions.NotFoundException;
import com.MiBiblioteca.biblioteca.repository.AutorRepository;
import com.MiBiblioteca.biblioteca.repository.EditorialRepository;
import com.MiBiblioteca.biblioteca.repository.PaisRepository;
import com.MiBiblioteca.biblioteca.service.interfaces.PaisService;
import com.MiBiblioteca.biblioteca.service.mapper.DtoMapper;
import com.MiBiblioteca.biblioteca.service.mapper.Texto;

import lombok.RequiredArgsConstructor;

@Service
@Transactional
@RequiredArgsConstructor
public class PaisServiceImpl implements PaisService {

    private final PaisRepository paisRepository;
    private final AutorRepository autorRepository;
    private final EditorialRepository editorialRepository;

    @Override
    @Transactional(readOnly = true)
    public List<PaisResponse> getAllPaises() {
        return paisRepository.findAll(Sort.by("nombre")).stream().map(DtoMapper::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public PaisResponse getPaisById(Long id) {
        return DtoMapper.toResponse(buscar(id));
    }

    @Override
    public PaisResponse createPais(PaisRequest request) {
        Pais pais = new Pais();
        pais.setNombre(Texto.limpiar(request.getNombre()));
        return DtoMapper.toResponse(paisRepository.save(pais));
    }

    @Override
    public PaisResponse updatePais(Long id, PaisRequest request) {
        Pais pais = buscar(id);
        pais.setNombre(Texto.limpiar(request.getNombre()));
        return DtoMapper.toResponse(paisRepository.save(pais));
    }

    @Override
    public void deletePais(Long id) {
        Pais pais = buscar(id);
        if (autorRepository.countByPais_IdPais(id) > 0 || editorialRepository.countByPais_IdPais(id) > 0) {
            throw new ConflictException("«" + pais.getNombre() + "» tiene autores o editoriales asociados y no se puede borrar.");
        }
        paisRepository.delete(pais);
    }

    private Pais buscar(Long id) {
        return paisRepository.findById(id).orElseThrow(() -> new NotFoundException("País no encontrado"));
    }
}
