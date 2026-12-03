package com.MiBiblioteca.biblioteca.service.mapper;

import com.MiBiblioteca.biblioteca.entity.*;
import com.MiBiblioteca.biblioteca.entity.dto.*;

/** Conversión entidad → DTO compartida por todos los services. */
public final class DtoMapper {

    private DtoMapper() { }

    public static LibroResponse toResponse(Libro libro) {
        LibroResponse dto = new LibroResponse();
        dto.setIdLibro(libro.getIdLibro());
        dto.setTitulo(libro.getTitulo());
        dto.setPaginas(libro.getPaginas());
        dto.setUbicacion(libro.getUbicacion() != null ? toResponse(libro.getUbicacion()) : null);
        dto.setAutores(libro.getAutores().stream().map(DtoMapper::toResponse).toList());
        dto.setSinAutor(dto.getAutores().isEmpty());
        dto.setGeneros(libro.getGeneros().stream().map(DtoMapper::toResponse).toList());
        dto.setEditoriales(libro.getEditoriales().stream().map(DtoMapper::toResponse).toList());
        return dto;
    }

    public static UbicacionResponse toResponse(Ubicacion ubicacion) {
        UbicacionResponse dto = new UbicacionResponse();
        dto.setIdUbicacion(ubicacion.getIdUbicacion());
        dto.setEstante(ubicacion.getEstante());
        dto.setIdBiblioteca(ubicacion.getBiblioteca().getIdBiblioteca());
        dto.setBiblioteca(ubicacion.getBiblioteca().getNombre());
        return dto;
    }

    public static AutorResponse toResponse(Autor autor) {
        AutorResponse dto = new AutorResponse();
        dto.setIdAutor(autor.getIdAutor());
        dto.setNombre(autor.getNombre());
        dto.setSexo(autor.getSexo());
        dto.setPais(autor.getPais() != null ? autor.getPais().getNombre() : null);
        return dto;
    }

    public static EditorialResponse toResponse(Editorial editorial) {
        EditorialResponse dto = new EditorialResponse();
        dto.setIdEditorial(editorial.getIdEditorial());
        dto.setNombre(editorial.getNombre());
        dto.setPais(editorial.getPais() != null ? editorial.getPais().getNombre() : null);
        return dto;
    }

    public static GeneroResponse toResponse(Genero genero) {
        GeneroResponse dto = new GeneroResponse();
        dto.setIdGenero(genero.getIdGenero());
        dto.setDescripcion(genero.getDescripcion());
        return dto;
    }

    public static PaisResponse toResponse(Pais pais) {
        PaisResponse dto = new PaisResponse();
        dto.setIdPais(pais.getIdPais());
        dto.setNombre(pais.getNombre());
        return dto;
    }

    public static DeseadoResponse toResponse(Deseado deseado) {
        DeseadoResponse dto = new DeseadoResponse();
        dto.setIdDeseado(deseado.getIdDeseado());
        dto.setTitulo(deseado.getTitulo());
        dto.setAutor(deseado.getAutor());
        dto.setUsuario(deseado.getUsuario() != null ? deseado.getUsuario().getNombre() : null);
        return dto;
    }

    public static UsuarioResponse toResponse(Usuario usuario) {
        UsuarioResponse dto = new UsuarioResponse();
        dto.setIdUsuario(usuario.getIdUsuario());
        dto.setNombre(usuario.getNombre());
        dto.setLibrosLeidos(usuario.getLibrosLeidos().stream().map(DtoMapper::toResponse).toList());
        dto.setListaDeseados(usuario.getListaDeseados().stream().map(DtoMapper::toResponse).toList());
        return dto;
    }
}
