package com.MiBiblioteca.biblioteca.service.interfaces;

import java.util.List;

import com.MiBiblioteca.biblioteca.entity.dto.BibliotecaRequest;
import com.MiBiblioteca.biblioteca.entity.dto.BibliotecaResponse;

public interface BibliotecaService {

    List<BibliotecaResponse> getAllBibliotecas();

    BibliotecaResponse createBiblioteca(BibliotecaRequest request);

    /** Renombra y ajusta la cantidad de estantes (solo quita estantes vacíos). */
    BibliotecaResponse updateBiblioteca(Long id, BibliotecaRequest request);

    void deleteBiblioteca(Long id);
}
