package com.MiBiblioteca.biblioteca.service.mapper;

import java.util.Comparator;

import com.MiBiblioteca.biblioteca.entity.*;
import com.MiBiblioteca.biblioteca.entity.dto.*;

/** Conversión entidad → DTO compartida por todos los services. */
public final class DtoMapper {

    private DtoMapper() { }

    /** El orden del selector de perfiles. */
    private static final Comparator<Usuario> POR_ORDEN =
            Comparator.comparing(Usuario::getOrden, Comparator.nullsLast(Comparator.naturalOrder()))
                    .thenComparing(Usuario::getIdUsuario);

    public static LibroResponse toResponse(Libro libro) {
        LibroResponse dto = new LibroResponse();
        dto.setIdLibro(libro.getIdLibro());
        dto.setTitulo(libro.getTitulo());
        dto.setPaginas(libro.getPaginas());
        dto.setUbicacion(libro.getUbicacion() != null ? toResponse(libro.getUbicacion()) : null);
        dto.setPosicion(libro.getPosicion());
        dto.setEspacioAntes(libro.getPosicion() != null && libro.isEspacioAntes());
        dto.setEstado(libro.getEstado());
        dto.setTenedor(libro.getTenedor() != null ? toPerfil(libro.getTenedor()) : null);
        dto.setFueraDesde(libro.getFueraDesde());
        dto.setLectores(libro.getLectores().stream()
                .sorted(POR_ORDEN)
                .map(DtoMapper::toPerfil).toList());
        dto.setVersion(libro.getVersion());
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
        dto.setTipo(ubicacion.getBiblioteca().getTipo());
        dto.setEtiqueta(ubicacion.etiqueta());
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

    public static PerfilResponse toPerfil(Usuario usuario) {
        PerfilResponse dto = new PerfilResponse();
        dto.setIdUsuario(usuario.getIdUsuario());
        dto.setNombre(usuario.getNombre());
        dto.setAvatar(usuario.getAvatar());
        dto.setOrden(usuario.getOrden());
        return dto;
    }

    /** Con los nombres guardados en el evento (los de ese momento), no los actuales. */
    public static EventoResponse toResponse(EventoLibro e) {
        EventoResponse dto = new EventoResponse();
        dto.setIdEvento(e.getIdEvento());
        dto.setTipo(e.getTipo());
        dto.setFecha(e.getFecha());
        dto.setIdLibro(e.getLibro() != null ? e.getLibro().getIdLibro() : null);
        dto.setLibroTitulo(e.getLibroTitulo());
        dto.setActor(new EventoResponse.Persona(e.getActor() != null ? e.getActor().getIdUsuario() : null, e.getActorNombre()));
        if (e.getTenedorNombre() != null) {
            dto.setTenedor(new EventoResponse.Persona(e.getTenedor() != null ? e.getTenedor().getIdUsuario() : null, e.getTenedorNombre()));
        }
        if (e.getOrigenBiblioteca() != null) dto.setOrigen(lugar(e.getOrigen(), e.getOrigenBiblioteca(), e.getOrigenEstante(), e.getOrigenEtiqueta()));
        if (e.getDestinoBiblioteca() != null) dto.setDestino(lugar(e.getDestino(), e.getDestinoBiblioteca(), e.getDestinoEstante(), e.getDestinoEtiqueta()));
        return dto;
    }

    private static EventoResponse.Lugar lugar(Ubicacion u, String biblioteca, Integer estante, String etiqueta) {
        return new EventoResponse.Lugar(
                u != null ? u.getIdUbicacion() : null,
                u != null ? u.getBiblioteca().getIdBiblioteca() : null,
                biblioteca, estante, etiqueta);
    }

    /** Si el perfil ya no existe, el autor queda solo con el nombre de ese momento. */
    public static ComentarioResponse toResponse(ComentarioLibro c) {
        ComentarioResponse dto = new ComentarioResponse();
        dto.setIdComentario(c.getIdComentario());
        dto.setIdLibro(c.getLibro().getIdLibro());
        PerfilResponse autor;
        if (c.getAutor() != null) {
            autor = toPerfil(c.getAutor());
        } else {
            autor = new PerfilResponse();
            autor.setNombre(c.getAutorNombre());
        }
        dto.setAutor(autor);
        dto.setTexto(c.getTexto());
        dto.setSpoiler(c.isSpoiler());
        dto.setFecha(c.getFecha());
        dto.setEditado(c.getEditado());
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
