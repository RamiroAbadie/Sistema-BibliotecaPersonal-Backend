package com.MiBiblioteca.biblioteca.service;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.MiBiblioteca.biblioteca.entity.ComentarioLibro;
import com.MiBiblioteca.biblioteca.entity.Libro;
import com.MiBiblioteca.biblioteca.entity.Usuario;
import com.MiBiblioteca.biblioteca.entity.dto.ComentarioRequest;
import com.MiBiblioteca.biblioteca.entity.dto.ComentarioResponse;
import com.MiBiblioteca.biblioteca.exceptions.InvalidRequestException;
import com.MiBiblioteca.biblioteca.exceptions.NotFoundException;
import com.MiBiblioteca.biblioteca.exceptions.ProhibidoException;
import com.MiBiblioteca.biblioteca.repository.ComentarioLibroRepository;
import com.MiBiblioteca.biblioteca.repository.LibroRepository;
import com.MiBiblioteca.biblioteca.service.interfaces.ComentarioService;
import com.MiBiblioteca.biblioteca.service.interfaces.PerfilService;
import com.MiBiblioteca.biblioteca.service.mapper.DtoMapper;
import com.MiBiblioteca.biblioteca.service.mapper.Texto;

import lombok.RequiredArgsConstructor;

@Service
@Transactional
@RequiredArgsConstructor
public class ComentarioServiceImpl implements ComentarioService {

    private static final Pattern ESPACIOS_DE_LINEA = Pattern.compile("[ \\t\\x0B\\f]+");
    private static final Pattern RENGLONES_VACIOS = Pattern.compile("\\n{3,}");

    private final ComentarioLibroRepository comentarioRepository;
    private final LibroRepository libroRepository;
    private final PerfilService perfilService;
    private final RegistroEventos eventos;

    @Override
    @Transactional(readOnly = true)
    public List<ComentarioResponse> listar(Long idLibro) {
        if (!libroRepository.existsById(idLibro)) throw new NotFoundException("Libro no encontrado");
        return comentarioRepository.findByLibro_IdLibroOrderByFechaAscIdComentarioAsc(idLibro).stream()
                .map(DtoMapper::toResponse).toList();
    }

    @Override
    public ComentarioResponse crear(Long idLibro, ComentarioRequest request, Long idPerfil) {
        Usuario autor = perfilService.requerirPerfilActivo(idPerfil);
        Libro libro = libroRepository.findById(idLibro).orElseThrow(() -> new NotFoundException("Libro no encontrado"));
        String clave = Texto.limpiar(request.getClientRequestId());
        if (clave != null) {
            Optional<ComentarioLibro> previo = comentarioRepository.findByClientRequestId(clave);
            if (previo.isPresent()) return DtoMapper.toResponse(previo.get());
        }
        ComentarioLibro c = new ComentarioLibro();
        c.setLibro(libro);
        c.setAutor(autor);
        c.setAutorNombre(autor.getNombre());
        c.setTexto(texto(request));
        c.setSpoiler(request.isSpoiler());
        c.setFecha(eventos.ahora());
        c.setClientRequestId(clave);
        return DtoMapper.toResponse(comentarioRepository.save(c));
    }

    @Override
    public ComentarioResponse editar(Long idLibro, Long idComentario, ComentarioRequest request, Long idPerfil) {
        Usuario actor = perfilService.requerirPerfilActivo(idPerfil);
        ComentarioLibro c = suyo(buscar(idLibro, idComentario), actor, "editar");
        String texto = texto(request);
        if (!texto.equals(c.getTexto()) || c.isSpoiler() != request.isSpoiler()) {
            c.setTexto(texto);
            c.setSpoiler(request.isSpoiler());
            c.setEditado(eventos.ahora());
        }
        return DtoMapper.toResponse(c);
    }

    @Override
    public void borrar(Long idLibro, Long idComentario, Long idPerfil) {
        Usuario actor = perfilService.requerirPerfilActivo(idPerfil);
        comentarioRepository.delete(suyo(buscar(idLibro, idComentario), actor, "borrar"));
    }

    private ComentarioLibro buscar(Long idLibro, Long idComentario) {
        return comentarioRepository.findById(idComentario)
                .filter(c -> c.getLibro().getIdLibro().equals(idLibro))
                .orElseThrow(() -> new NotFoundException("Ese comentario ya no existe"));
    }

    private static ComentarioLibro suyo(ComentarioLibro c, Usuario actor, String accion) {
        if (c.getAutor() == null || !c.getAutor().getIdUsuario().equals(actor.getIdUsuario())) {
            throw new ProhibidoException("Solo " + c.getAutorNombre() + " puede " + accion + " este comentario.");
        }
        return c;
    }

    /** Sin espacios de más pero con los renglones que escribió la persona (como mucho uno en blanco seguido). */
    private static String texto(ComentarioRequest request) {
        String t = request.getTexto() == null ? "" : request.getTexto().replace("\r\n", "\n").replace('\r', '\n');
        t = ESPACIOS_DE_LINEA.matcher(t).replaceAll(" ");
        t = t.lines().map(String::strip).reduce((a, b) -> a + "\n" + b).orElse("").strip();
        t = RENGLONES_VACIOS.matcher(t).replaceAll("\n\n");
        if (t.isEmpty()) throw new InvalidRequestException(Map.of("texto", "Escribí el comentario"));
        return t;
    }
}
