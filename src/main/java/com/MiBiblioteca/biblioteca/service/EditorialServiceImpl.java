package com.MiBiblioteca.biblioteca.service;

import java.util.List;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.MiBiblioteca.biblioteca.entity.Editorial;
import com.MiBiblioteca.biblioteca.entity.Pais;
import com.MiBiblioteca.biblioteca.entity.dto.EditorialRequest;
import com.MiBiblioteca.biblioteca.entity.dto.EditorialResponse;
import com.MiBiblioteca.biblioteca.exceptions.ConflictException;
import com.MiBiblioteca.biblioteca.exceptions.NotFoundException;
import com.MiBiblioteca.biblioteca.repository.EditorialRepository;
import com.MiBiblioteca.biblioteca.repository.LibroRepository;
import com.MiBiblioteca.biblioteca.repository.PaisRepository;
import com.MiBiblioteca.biblioteca.service.interfaces.EditorialService;
import com.MiBiblioteca.biblioteca.service.mapper.DtoMapper;
import com.MiBiblioteca.biblioteca.service.mapper.Texto;

import lombok.RequiredArgsConstructor;

@Service
@Transactional
@RequiredArgsConstructor
public class EditorialServiceImpl implements EditorialService {

    private final EditorialRepository editorialRepository;
    private final PaisRepository paisRepository;
    private final LibroRepository libroRepository;

    @Override
    @Transactional(readOnly = true)
    public List<EditorialResponse> getAllEditoriales() {
        return editorialRepository.findAll(Sort.by("nombre")).stream().map(DtoMapper::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public EditorialResponse getEditorialById(Long id) {
        return DtoMapper.toResponse(buscar(id));
    }

    @Override
    public EditorialResponse createEditorial(EditorialRequest request) {
        Editorial editorial = new Editorial();
        aplicar(editorial, request);
        return DtoMapper.toResponse(editorialRepository.save(editorial));
    }

    @Override
    public EditorialResponse updateEditorial(Long id, EditorialRequest request) {
        Editorial editorial = buscar(id);
        aplicar(editorial, request);
        return DtoMapper.toResponse(editorialRepository.save(editorial));
    }

    @Override
    public void deleteEditorial(Long id) {
        Editorial editorial = buscar(id);
        long libros = libroRepository.countByEditoriales_IdEditorial(id);
        if (libros > 0) {
            throw new ConflictException("«" + editorial.getNombre() + "» figura en " + libros
                    + (libros == 1 ? " libro" : " libros") + " y no se puede borrar.");
        }
        editorialRepository.delete(editorial);
    }

    private void aplicar(Editorial editorial, EditorialRequest request) {
        editorial.setNombre(Texto.limpiar(request.getNombre()));
        Pais pais = paisRepository.findById(request.getPaisId())
                .orElseThrow(() -> new NotFoundException("País no encontrado"));
        editorial.setPais(pais);
    }

    private Editorial buscar(Long id) {
        return editorialRepository.findById(id).orElseThrow(() -> new NotFoundException("Editorial no encontrada"));
    }
}
