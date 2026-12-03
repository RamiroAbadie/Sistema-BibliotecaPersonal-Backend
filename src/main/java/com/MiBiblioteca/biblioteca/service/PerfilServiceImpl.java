package com.MiBiblioteca.biblioteca.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.MiBiblioteca.biblioteca.entity.Usuario;
import com.MiBiblioteca.biblioteca.entity.dto.PerfilResponse;
import com.MiBiblioteca.biblioteca.exceptions.NotFoundException;
import com.MiBiblioteca.biblioteca.exceptions.PerfilException;
import com.MiBiblioteca.biblioteca.repository.UsuarioRepository;
import com.MiBiblioteca.biblioteca.service.interfaces.PerfilService;
import com.MiBiblioteca.biblioteca.service.mapper.DtoMapper;

import lombok.RequiredArgsConstructor;

/**
 * Perfiles de la casa: son los usuarios existentes (mismos IDs, leídos y
 * deseos). No tienen contraseña: identifican quién hace cada cosa en una red
 * familiar de confianza.
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class PerfilServiceImpl implements PerfilService {

    private final UsuarioRepository usuarioRepository;

    @Override
    public List<PerfilResponse> getAllPerfiles() {
        return usuarioRepository.findAllByOrderByOrdenAscIdUsuarioAsc().stream().map(DtoMapper::toPerfil).toList();
    }

    @Override
    public PerfilResponse getPerfilById(Long id) {
        return usuarioRepository.findById(id).map(DtoMapper::toPerfil)
                .orElseThrow(() -> new NotFoundException("Perfil no encontrado"));
    }

    @Override
    public Usuario requerirPerfilActivo(Long idPerfil) {
        if (idPerfil == null) throw PerfilException.requerido();
        return usuarioRepository.findById(idPerfil).orElseThrow(PerfilException::inexistente);
    }
}
