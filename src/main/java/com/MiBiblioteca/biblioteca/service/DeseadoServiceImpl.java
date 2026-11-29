package com.MiBiblioteca.biblioteca.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.MiBiblioteca.biblioteca.entity.Deseado;
import com.MiBiblioteca.biblioteca.entity.Usuario;
import com.MiBiblioteca.biblioteca.entity.dto.DeseadoRequest;
import com.MiBiblioteca.biblioteca.entity.dto.DeseadoResponse;
import com.MiBiblioteca.biblioteca.exceptions.NotFoundException;
import com.MiBiblioteca.biblioteca.repository.DeseadoRepository;
import com.MiBiblioteca.biblioteca.repository.UsuarioRepository;
import com.MiBiblioteca.biblioteca.service.interfaces.DeseadoService;
import com.MiBiblioteca.biblioteca.service.mapper.DtoMapper;
import com.MiBiblioteca.biblioteca.service.mapper.Texto;

import lombok.RequiredArgsConstructor;

@Service
@Transactional
@RequiredArgsConstructor
public class DeseadoServiceImpl implements DeseadoService {

    private final DeseadoRepository deseadoRepository;
    private final UsuarioRepository usuarioRepository;

    @Override
    @Transactional(readOnly = true)
    public List<DeseadoResponse> getAllDeseados() {
        return deseadoRepository.findAll().stream().map(DtoMapper::toResponse).toList();
    }

    @Override
    public DeseadoResponse agregarDeseado(Long idUsuario, DeseadoRequest request) {
        Usuario usuario = usuarioRepository.findById(idUsuario)
                .orElseThrow(() -> new NotFoundException("Usuario no encontrado"));

        Deseado deseado = new Deseado();
        deseado.setTitulo(Texto.limpiar(request.getTitulo()));
        deseado.setAutor(Texto.limpiar(request.getAutor()));
        deseado.setUsuario(usuario);
        return DtoMapper.toResponse(deseadoRepository.save(deseado));
    }

    @Override
    public void eliminarDeseado(Long idDeseado) {
        // Antes ignoraba en silencio un ID inexistente
        if (!deseadoRepository.existsById(idDeseado)) {
            throw new NotFoundException("Deseado no encontrado");
        }
        deseadoRepository.deleteById(idDeseado);
    }
}
