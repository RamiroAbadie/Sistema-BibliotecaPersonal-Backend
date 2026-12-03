package com.MiBiblioteca.biblioteca.service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.MiBiblioteca.biblioteca.entity.*;
import com.MiBiblioteca.biblioteca.entity.dto.*;
import com.MiBiblioteca.biblioteca.exceptions.InvalidRequestException;
import com.MiBiblioteca.biblioteca.exceptions.NotFoundException;
import com.MiBiblioteca.biblioteca.repository.*;
import com.MiBiblioteca.biblioteca.service.interfaces.LibroService;
import com.MiBiblioteca.biblioteca.service.mapper.DtoMapper;
import com.MiBiblioteca.biblioteca.service.mapper.Texto;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class LibroServiceImpl implements LibroService {

    private final LibroRepository libroRepository;
    private final UbicacionRepository ubicacionRepository;
    private final AutorRepository autorRepository;
    private final GeneroRepository generoRepository;
    private final EditorialRepository editorialRepository;
    private final PaisRepository paisRepository;
    private final TransactionTemplate transactionTemplate;

    @Override
    @Transactional(readOnly = true)
    public List<LibroResponse> getAllLibros() {
        return libroRepository.findAll().stream().map(DtoMapper::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public LibroResponse getLibroById(Long id) {
        return DtoMapper.toResponse(buscarLibro(id));
    }

    /**
     * Sin @Transactional a propósito: la transacción la abre el TransactionTemplate
     * para poder recuperarse de una carrera entre dos envíos del mismo borrador
     * (la restricción única de client_request_id hace fallar al segundo, que
     * entonces devuelve el libro creado por el primero).
     */
    @Override
    public LibroResponse createLibro(LibroRequest request) {
        String clave = Texto.limpiar(request.getClientRequestId());
        try {
            return transactionTemplate.execute(status -> {
                if (clave != null) {
                    Optional<Libro> previo = libroRepository.findByClientRequestId(clave);
                    if (previo.isPresent()) return DtoMapper.toResponse(previo.get());
                }
                Libro libro = new Libro();
                libro.setClientRequestId(clave);
                aplicar(libro, request);
                return DtoMapper.toResponse(libroRepository.saveAndFlush(libro));
            });
        } catch (DataIntegrityViolationException ex) {
            if (clave == null) throw ex;
            return transactionTemplate.execute(status -> libroRepository.findByClientRequestId(clave)
                    .map(DtoMapper::toResponse)
                    .orElseThrow(() -> ex));
        }
    }

    @Override
    @Transactional
    public LibroResponse updateLibro(Long id, LibroRequest request) {
        Libro libro = buscarLibro(id);
        aplicar(libro, request);
        return DtoMapper.toResponse(libroRepository.save(libro));
    }

    @Override
    @Transactional
    public LibroResponse moverLibro(Long id, Long ubicacionId) {
        Libro libro = buscarLibro(id);
        Ubicacion destino = ubicacionRepository.findById(ubicacionId)
                .orElseThrow(() -> new InvalidRequestException(
                        Map.of("ubicacionId", "El estante elegido ya no existe. Elegí otro.")));
        libro.setUbicacion(destino);
        return DtoMapper.toResponse(libro);
    }

    @Override
    @Transactional
    public void deleteLibro(Long id) {
        Libro libro = buscarLibro(id);
        libroRepository.quitarDeLeidos(id);
        libroRepository.delete(libro);
    }

    private Libro buscarLibro(Long id) {
        return libroRepository.findById(id).orElseThrow(() -> new NotFoundException("Libro no encontrado"));
    }

    // ── Resolución de relaciones ─────────────────────────────────────────────

    /**
     * Valida todo el request y vuelca los datos en el libro. Los registros
     * nuevos se insertan dentro de la transacción en curso: si cualquier cosa
     * falla (incluida una validación posterior) se revierte todo.
     */
    private void aplicar(Libro libro, LibroRequest req) {
        Map<String, String> errores = new LinkedHashMap<>();
        PaisResolver paises = new PaisResolver();

        Ubicacion ubicacion = ubicacionRepository.findById(req.getUbicacionId()).orElse(null);
        if (ubicacion == null) errores.put("ubicacionId", "El estante elegido ya no existe. Elegí otro.");

        // Sin autor: lista vacía (la coherencia con sinAutor ya la validó @AutoresOSinAutor)
        List<Autor> autores = req.isSinAutor() || req.getAutores() == null
                ? new ArrayList<>()
                : resolverAutores(req.getAutores(), paises, errores);
        List<Editorial> editoriales = resolverEditoriales(req.getEditoriales(), paises, errores);
        List<Genero> generos = resolverGeneros(req.getGeneros(), errores);

        if (!errores.isEmpty()) throw new InvalidRequestException(errores);

        libro.setTitulo(Texto.limpiar(req.getTitulo()));
        libro.setPaginas(req.getPaginas());
        libro.setUbicacion(ubicacion);
        libro.setAutores(autores);
        libro.setEditoriales(editoriales);
        libro.setGeneros(generos);
    }

    private List<Autor> resolverAutores(List<AutorInput> entradas, PaisResolver paises, Map<String, String> errores) {
        List<Autor> resultado = new ArrayList<>();
        Map<String, Autor> nuevos = new HashMap<>();
        for (int i = 0; i < entradas.size(); i++) {
            AutorInput in = entradas.get(i);
            String campo = "autores[" + i + "]";
            if (in.getIdAutor() != null) {
                autorRepository.findById(in.getIdAutor()).ifPresentOrElse(
                        a -> agregarSinRepetir(resultado, a, Autor::getIdAutor),
                        () -> errores.put(campo, "Uno de los autores elegidos ya no existe. Quitalo y volvé a elegirlo."));
                continue;
            }
            String nombre = Texto.limpiar(in.getNombre());
            int antes = errores.size();
            if (nombre == null) errores.put(campo + ".nombre", "Ingresá el nombre del autor");
            if (in.getSexo() == null) errores.put(campo + ".sexo", "Elegí el sexo de " + etiqueta(nombre, "este autor"));
            Pais pais = paises.resolver(in.getPaisId(), in.getPaisNombre(), campo + ".pais", etiqueta(nombre, "este autor"), errores);
            if (errores.size() > antes) continue;

            Autor autor = nuevos.computeIfAbsent(Texto.normalizar(nombre), k -> {
                Autor a = new Autor();
                a.setNombre(nombre);
                a.setSexo(in.getSexo());
                a.setPais(pais);
                return autorRepository.save(a);
            });
            agregarSinRepetir(resultado, autor, Autor::getIdAutor);
        }
        return resultado;
    }

    private List<Editorial> resolverEditoriales(List<EditorialInput> entradas, PaisResolver paises, Map<String, String> errores) {
        List<Editorial> resultado = new ArrayList<>();
        Map<String, Editorial> nuevas = new HashMap<>();
        for (int i = 0; i < entradas.size(); i++) {
            EditorialInput in = entradas.get(i);
            String campo = "editoriales[" + i + "]";
            if (in.getIdEditorial() != null) {
                editorialRepository.findById(in.getIdEditorial()).ifPresentOrElse(
                        e -> agregarSinRepetir(resultado, e, Editorial::getIdEditorial),
                        () -> errores.put(campo, "Una de las editoriales elegidas ya no existe. Quitala y volvé a elegirla."));
                continue;
            }
            String nombre = Texto.limpiar(in.getNombre());
            int antes = errores.size();
            if (nombre == null) errores.put(campo + ".nombre", "Ingresá el nombre de la editorial");
            Pais pais = paises.resolver(in.getPaisId(), in.getPaisNombre(), campo + ".pais", etiqueta(nombre, "esta editorial"), errores);
            if (errores.size() > antes) continue;

            Editorial editorial = nuevas.computeIfAbsent(Texto.normalizar(nombre), k -> {
                Editorial e = new Editorial();
                e.setNombre(nombre);
                e.setPais(pais);
                return editorialRepository.save(e);
            });
            agregarSinRepetir(resultado, editorial, Editorial::getIdEditorial);
        }
        return resultado;
    }

    private List<Genero> resolverGeneros(List<GeneroInput> entradas, Map<String, String> errores) {
        List<Genero> resultado = new ArrayList<>();
        Map<String, Genero> porNombre = null;
        for (int i = 0; i < entradas.size(); i++) {
            GeneroInput in = entradas.get(i);
            String campo = "generos[" + i + "]";
            if (in.getIdGenero() != null) {
                generoRepository.findById(in.getIdGenero()).ifPresentOrElse(
                        g -> agregarSinRepetir(resultado, g, Genero::getIdGenero),
                        () -> errores.put(campo, "Uno de los géneros elegidos ya no existe. Quitalo y volvé a elegirlo."));
                continue;
            }
            String descripcion = Texto.limpiar(in.getDescripcion());
            if (descripcion == null) {
                errores.put(campo + ".descripcion", "Ingresá el nombre del género");
                continue;
            }
            // Un género nuevo con el mismo nombre que uno existente se reutiliza:
            // a diferencia de autores, no existen "géneros homónimos".
            if (porNombre == null) {
                porNombre = new HashMap<>();
                for (Genero g : generoRepository.findAll()) porNombre.putIfAbsent(Texto.normalizar(g.getDescripcion()), g);
            }
            Genero genero = porNombre.computeIfAbsent(Texto.normalizar(descripcion), k -> {
                Genero g = new Genero();
                g.setDescripcion(descripcion);
                return generoRepository.save(g);
            });
            agregarSinRepetir(resultado, genero, Genero::getIdGenero);
        }
        return resultado;
    }

    private static <T> void agregarSinRepetir(List<T> lista, T item, Function<T, Long> id) {
        Long buscado = id.apply(item);
        if (lista.stream().noneMatch(x -> id.apply(x).equals(buscado))) lista.add(item);
    }

    private static String etiqueta(String nombre, String porDefecto) {
        return nombre != null ? "«" + nombre + "»" : porDefecto;
    }

    /** Resuelve países por ID o por nombre (reutiliza uno igual o lo crea una sola vez por request). */
    private class PaisResolver {
        private Map<String, Pais> porNombre;

        Pais resolver(Long paisId, String paisNombre, String campo, String de, Map<String, String> errores) {
            if (paisId != null) {
                Optional<Pais> pais = paisRepository.findById(paisId);
                if (pais.isEmpty()) errores.put(campo, "El país elegido para " + de + " ya no existe");
                return pais.orElse(null);
            }
            String nombre = Texto.limpiar(paisNombre);
            if (nombre == null) {
                errores.put(campo, "Elegí el país de " + de);
                return null;
            }
            if (porNombre == null) {
                porNombre = new HashMap<>();
                for (Pais p : paisRepository.findAll()) porNombre.putIfAbsent(Texto.normalizar(p.getNombre()), p);
            }
            return porNombre.computeIfAbsent(Texto.normalizar(nombre), k -> {
                Pais p = new Pais();
                p.setNombre(nombre);
                return paisRepository.save(p);
            });
        }
    }
}
