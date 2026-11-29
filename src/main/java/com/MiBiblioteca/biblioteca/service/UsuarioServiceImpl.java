package com.MiBiblioteca.biblioteca.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.MiBiblioteca.biblioteca.entity.Libro;
import com.MiBiblioteca.biblioteca.entity.Usuario;
import com.MiBiblioteca.biblioteca.entity.dto.UsuarioRequest;
import com.MiBiblioteca.biblioteca.entity.dto.UsuarioResponse;
import com.MiBiblioteca.biblioteca.exceptions.NotFoundException;
import com.MiBiblioteca.biblioteca.repository.LibroRepository;
import com.MiBiblioteca.biblioteca.repository.UsuarioRepository;
import com.MiBiblioteca.biblioteca.service.interfaces.UsuarioService;
import com.MiBiblioteca.biblioteca.service.mapper.DtoMapper;
import com.MiBiblioteca.biblioteca.service.mapper.Texto;

import lombok.RequiredArgsConstructor;

@Service
@Transactional
@RequiredArgsConstructor
public class UsuarioServiceImpl implements UsuarioService {

    private final UsuarioRepository usuarioRepository;
    private final LibroRepository libroRepository;

    @Override
    public UsuarioResponse crearUsuario(UsuarioRequest request) {
        Usuario usuario = new Usuario();
        usuario.setNombre(Texto.limpiar(request.getNombre()));
        return DtoMapper.toResponse(usuarioRepository.save(usuario));
    }

    @Override
    @Transactional(readOnly = true)
    public List<UsuarioResponse> getAllUsuarios() {
        return usuarioRepository.findAll().stream().map(DtoMapper::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public UsuarioResponse obtenerPorId(Long id) {
        return DtoMapper.toResponse(buscarUsuario(id));
    }

    @Override
    public UsuarioResponse marcarLibroLeido(Long idUsuario, Long idLibro) {
        Usuario usuario = buscarUsuario(idUsuario);
        Libro libro = buscarLibro(idLibro);
        if (!usuario.getLibrosLeidos().contains(libro)) {
            usuario.getLibrosLeidos().add(libro);
        }
        return DtoMapper.toResponse(usuario);
    }

    @Override
    public UsuarioResponse quitarLibroLeido(Long idUsuario, Long idLibro) {
        Usuario usuario = buscarUsuario(idUsuario);
        usuario.getLibrosLeidos().remove(buscarLibro(idLibro));
        return DtoMapper.toResponse(usuario);
    }

    private Usuario buscarUsuario(Long id) {
        return usuarioRepository.findById(id).orElseThrow(() -> new NotFoundException("Usuario no encontrado"));
    }

    private Libro buscarLibro(Long id) {
        return libroRepository.findById(id).orElseThrow(() -> new NotFoundException("Libro no encontrado"));
    }
}
