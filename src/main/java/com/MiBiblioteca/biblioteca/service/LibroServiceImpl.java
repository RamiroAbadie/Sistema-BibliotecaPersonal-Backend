package com.MiBiblioteca.biblioteca.service;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.MiBiblioteca.biblioteca.entity.*;
import com.MiBiblioteca.biblioteca.entity.dto.*;
import com.MiBiblioteca.biblioteca.enums.EstadoLibro;
import com.MiBiblioteca.biblioteca.enums.TipoEvento;
import com.MiBiblioteca.biblioteca.exceptions.ConflictException;
import com.MiBiblioteca.biblioteca.exceptions.InvalidRequestException;
import com.MiBiblioteca.biblioteca.exceptions.NotFoundException;
import com.MiBiblioteca.biblioteca.repository.*;
import com.MiBiblioteca.biblioteca.service.interfaces.LibroService;
import com.MiBiblioteca.biblioteca.service.interfaces.PerfilService;
import com.MiBiblioteca.biblioteca.service.mapper.DtoMapper;
import com.MiBiblioteca.biblioteca.service.mapper.Texto;

import com.MiBiblioteca.biblioteca.service.foto.HistorialAnalisisFoto;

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
    private final UsuarioRepository usuarioRepository;
    private final EventoLibroRepository eventoRepository;
    private final PerfilService perfilService;
    private final RegistroEventos eventos;
    private final TransactionTemplate transactionTemplate;
    private final HistorialAnalisisFoto historialAnalisisFoto;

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
    public LibroResponse createLibro(LibroRequest request, Long idPerfil) {
        String clave = Texto.limpiar(request.getClientRequestId());
        try {
            return transactionTemplate.execute(status -> {
                Usuario actor = perfilService.requerirPerfilActivo(idPerfil);
                if (clave != null) {
                    Optional<Libro> previo = libroRepository.findByClientRequestId(clave);
                    if (previo.isPresent()) return DtoMapper.toResponse(previo.get());
                }
                Libro libro = new Libro();
                libro.setClientRequestId(clave);
                aplicar(libro, request);
                libroRepository.saveAndFlush(libro);
                eventos.nuevo(TipoEvento.AGREGADO, libro, actor, null).destino(libro.getUbicacion()).guardar();
                if (request.getAnalisisFotoId() != null) {
                    historialAnalisisFoto.marcarCargado(request.getAnalisisFotoId(), libro.getIdLibro());
                }
                return DtoMapper.toResponse(libro);
            });
        } catch (DataIntegrityViolationException ex) {
            if (clave == null) throw ex;
            return transactionTemplate.execute(status -> libroRepository.findByClientRequestId(clave)
                    .map(DtoMapper::toResponse)
                    .orElseThrow(() -> ex));
        }
    }

    // ── Operaciones sobre el ejemplar físico ─────────────────────────────────
    //
    // Todas bloquean la fila del libro (SELECT … FOR UPDATE) antes de leer su
    // estado: dos personas que tocan a la vez «Lo estoy leyendo» se ejecutan
    // de a una y la segunda ve que ya lo tiene la primera. READ_COMMITTED para
    // que, después de esperar el bloqueo, también vea el evento que guardó la
    // otra (un reintento con el mismo clientRequestId no duplica nada).

    /**
     * Mientras el libro está afuera no se cambia el estante habitual por
     * edición: se hace al devolverlo, así la salida no se pierde. Con una
     * versión vieja, cambiar la ubicación desharía una mudanza, salida o
     * devolución hecha desde otro dispositivo: se rechaza.
     */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public LibroResponse updateLibro(Long id, LibroRequest request, Long idPerfil) {
        Libro libro = bloquearLibro(id);
        Usuario actor = perfilService.requerirPerfilActivo(idPerfil);
        Ubicacion origen = libro.getUbicacion();
        boolean cambiaUbicacion = !Objects.equals(request.getUbicacionId(), origen.getIdUbicacion());
        if (cambiaUbicacion && request.getVersion() != null && !request.getVersion().equals(libro.getVersion())) {
            throw new ConflictException("Mientras editabas, alguien cambió dónde está «" + libro.getTitulo() + "»: "
                    + estadoActual(libro) + ". Revisá la ubicación y volvé a guardar.");
        }
        if (cambiaUbicacion && libro.getEstado() != EstadoLibro.EN_ESTANTE) {
            throw new InvalidRequestException(Map.of("ubicacionId", quienLoTiene(libro)
                    + ". Para cambiarlo de estante, registrá la devolución eligiendo el estante nuevo."));
        }
        aplicar(libro, request);
        libroRepository.saveAndFlush(libro);
        if (cambiaUbicacion) {
            eventos.nuevo(TipoEvento.MOVIDO, libro, actor, null).origen(origen).destino(libro.getUbicacion()).guardar();
        }
        return DtoMapper.toResponse(libro);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public LibroResponse moverLibro(Long id, MoverLibroRequest request, Long idPerfil) {
        Libro libro = bloquearLibro(id);
        Usuario actor = perfilService.requerirPerfilActivo(idPerfil);
        String clave = Texto.limpiar(request.getClientRequestId());
        if (yaRegistrado(clave)) return DtoMapper.toResponse(libro);

        Ubicacion destino = buscarEstante(request.getUbicacionId());
        if (libro.getEstado() != EstadoLibro.EN_ESTANTE) {
            throw new ConflictException(quienLoTiene(libro)
                    + ". Cuando vuelva, registrá la devolución eligiendo el estante nuevo.");
        }
        Ubicacion origen = libro.getUbicacion();
        if (origen.getIdUbicacion().equals(destino.getIdUbicacion())) return DtoMapper.toResponse(libro);

        dejarLugar(libro, destino);
        libro.cambiarDeEstante(destino);
        libroRepository.saveAndFlush(libro);
        eventos.nuevo(TipoEvento.MOVIDO, libro, actor, clave).origen(origen).destino(destino).guardar();
        return DtoMapper.toResponse(libro);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public LibroResponse sacarLibro(Long id, SalidaLibroRequest request, Long idPerfil) {
        Libro libro = bloquearLibro(id);
        Usuario actor = perfilService.requerirPerfilActivo(idPerfil);
        EstadoLibro modo = request.getModo();
        if (modo == EstadoLibro.EN_ESTANTE) {
            throw new InvalidRequestException(Map.of("modo", "Para volver a ponerlo en el estante usá «Devolver al estante»"));
        }
        String clave = Texto.limpiar(request.getClientRequestId());
        if (yaRegistrado(clave)) return DtoMapper.toResponse(libro);

        Usuario tenedor = request.getTenedorId() == null || request.getTenedorId().equals(actor.getIdUsuario())
                ? actor
                : usuarioRepository.findById(request.getTenedorId()).orElseThrow(() -> new InvalidRequestException(
                        Map.of("tenedorId", "La persona elegida ya no tiene perfil. Elegí otra.")));
        TipoEvento tipo = modo == EstadoLibro.LEYENDO ? TipoEvento.LEYENDO : TipoEvento.FUERA;

        if (libro.getEstado() == EstadoLibro.EN_ESTANTE) {
            libro.setEstado(modo);
            libro.setTenedor(tenedor);
            libro.setFueraDesde(eventos.ahora());
            libroRepository.saveAndFlush(libro);
            eventos.nuevo(tipo, libro, actor, clave).tenedor(tenedor).origen(libro.getUbicacion()).guardar();
        } else if (libro.getTenedor().getIdUsuario().equals(tenedor.getIdUsuario())) {
            // Ya lo tiene esa persona: solo cambia si lo está leyendo o no
            if (libro.getEstado() != modo) {
                libro.setEstado(modo);
                libroRepository.saveAndFlush(libro);
                eventos.nuevo(tipo, libro, actor, clave).tenedor(tenedor).guardar();
            }
        } else {
            throw new ConflictException("«" + libro.getTitulo() + "» ya no está en el estante. " + quienLoTiene(libro) + ".");
        }
        return DtoMapper.toResponse(libro);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public LibroResponse devolverLibro(Long id, DevolucionLibroRequest request, Long idPerfil) {
        Libro libro = bloquearLibro(id);
        Usuario actor = perfilService.requerirPerfilActivo(idPerfil);
        String clave = Texto.limpiar(request.getClientRequestId());
        if (yaRegistrado(clave)) return DtoMapper.toResponse(libro);

        if (libro.getEstado() == EstadoLibro.EN_ESTANTE) {
            String quien = eventoRepository.findFirstByLibro_IdLibroOrderByFechaDescIdEventoDesc(id)
                    .filter(e -> e.getTipo() == TipoEvento.DEVUELTO)
                    .map(e -> " Lo devolvió " + e.getActorNombre() + ".")
                    .orElse("");
            throw new ConflictException("«" + libro.getTitulo() + "» ya está en su estante: "
                    + lugar(libro.getUbicacion()) + "." + quien);
        }
        Ubicacion habitual = libro.getUbicacion();
        Ubicacion destino = request.getUbicacionId() == null ? habitual : buscarEstante(request.getUbicacionId());
        Usuario loTenia = libro.getTenedor();
        // Primero el leído: en el historial (lo más nuevo arriba) queda debajo de la devolución
        if (request.isTerminado()) anotarLectura(libro, loTenia, actor);

        dejarLugar(libro, destino);
        libro.cambiarDeEstante(destino);
        libro.setEstado(EstadoLibro.EN_ESTANTE);
        libro.setTenedor(null);
        libro.setFueraDesde(null);
        libroRepository.saveAndFlush(libro);
        eventos.nuevo(TipoEvento.DEVUELTO, libro, actor, clave)
                .tenedor(loTenia)
                // origen: el estante habitual anterior, solo si cambió
                .origen(habitual.getIdUbicacion().equals(destino.getIdUbicacion()) ? null : habitual)
                .destino(destino)
                .guardar();
        return DtoMapper.toResponse(libro);
    }

    // ── Leídos ───────────────────────────────────────────────────────────────
    //
    // También con la fila del libro bloqueada: un doble toque no duplica el
    // evento LEIDO. No cambian la versión del libro (no es un dato del ejemplar).

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public LibroResponse marcarLeido(Long id, Long idPerfil) {
        Libro libro = bloquearLibro(id);
        Usuario lector = perfilService.requerirPerfilActivo(idPerfil);
        anotarLectura(libro, lector, lector);
        return DtoMapper.toResponse(libro);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public LibroResponse desmarcarLeido(Long id, Long idPerfil) {
        Libro libro = bloquearLibro(id);
        Usuario lector = perfilService.requerirPerfilActivo(idPerfil);
        if (usuarioRepository.desmarcarLeido(lector.getIdUsuario(), id) > 0) {
            eventoRepository.borrarLeidos(id, lector.getIdUsuario());
            libro.getLectores().removeIf(u -> u.getIdUsuario().equals(lector.getIdUsuario()));
        }
        return DtoMapper.toResponse(libro);
    }

    /** Anota al lector y deja el evento LEIDO, salvo que ya lo tuviera como leído. */
    private void anotarLectura(Libro libro, Usuario lector, Usuario actor) {
        if (lector == null) return;
        boolean yaLoLeyo = libro.getLectores().stream().anyMatch(u -> u.getIdUsuario().equals(lector.getIdUsuario()));
        if (yaLoLeyo) return;
        usuarioRepository.marcarLeido(lector.getIdUsuario(), libro.getIdLibro());
        libro.getLectores().add(lector);
        eventos.nuevo(TipoEvento.LEIDO, libro, actor, null).tenedor(lector).guardar();
    }

    // ── Orden dentro del estante ─────────────────────────────────────────────
    //
    // Bloquea las filas de todos los libros del estante: una mudanza o una
    // devolución simultánea espera, o ya terminó y el libro no está más acá.

    /** Como se muestran: primero los que tienen lugar, en su orden; después el resto, por título. */
    private static final Comparator<Libro> EN_EL_ESTANTE;
    static {
        Collator collator = Collator.getInstance(Locale.forLanguageTag("es"));
        collator.setStrength(Collator.PRIMARY);
        EN_EL_ESTANTE = Comparator.comparing(Libro::getPosicion, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(Libro::getTitulo, collator)
                .thenComparing(Libro::getIdLibro);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public List<LibroResponse> ordenarEstante(Long idUbicacion, OrdenEstanteRequest request) {
        if (!ubicacionRepository.existsById(idUbicacion)) throw new NotFoundException("Estante no encontrado");
        List<Long> orden = request.getLibros();
        if (new HashSet<>(orden).size() != orden.size()) {
            throw new InvalidRequestException(Map.of("libros", "Un libro aparece dos veces en el orden"));
        }
        Set<Long> espacios = request.getEspacios() == null ? Set.of() : new HashSet<>(request.getEspacios());
        if (!new HashSet<>(orden).containsAll(espacios)) {
            throw new InvalidRequestException(Map.of("espacios", "Cada espacio tiene que estar antes de un libro del orden"));
        }
        Map<Long, Libro> delEstante = libroRepository.bloquearEstante(idUbicacion).stream()
                .collect(Collectors.toMap(Libro::getIdLibro, Function.identity()));
        List<Long> ajenos = orden.stream().filter(id -> !delEstante.containsKey(id)).toList();
        if (!ajenos.isEmpty()) {
            String cual = libroRepository.findAllById(ajenos).stream().findFirst()
                    .map(l -> "«" + l.getTitulo() + "» pasó a " + lugar(l.getUbicacion()))
                    .orElse("se borró uno de los libros");
            throw new ConflictException("Mientras ordenabas, " + cual + ". Revisá el orden y volvé a guardar.");
        }
        delEstante.values().forEach(l -> { l.setPosicion(null); l.setEspacioAntes(false); });
        for (int i = 0; i < orden.size(); i++) {
            Libro l = delEstante.get(orden.get(i));
            l.setPosicion(i + 1);
            l.setEspacioAntes(i > 0 && espacios.contains(l.getIdLibro())); // antes del primero no hay tanda que separar
        }
        libroRepository.flush();
        return delEstante.values().stream().sorted(EN_EL_ESTANTE).map(DtoMapper::toResponse).toList();
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void deleteLibro(Long id, Long idPerfil) {
        Libro libro = bloquearLibro(id);
        Usuario actor = perfilService.requerirPerfilActivo(idPerfil);
        dejarLugar(libro, null);
        // El historial del libro se conserva (con su título) y queda este último evento
        eventos.nuevo(TipoEvento.ELIMINADO, libro, actor, null).sinLibro()
                .origen(libro.getUbicacion()).tenedor(libro.getTenedor()).guardar();
        libroRepository.quitarDeLeidos(id);
        libroRepository.delete(libro);
    }

    /**
     * Antes de que el libro deje su lugar (pasa a otro estante o se borra): si
     * empezaba una tanda, el espacio pasa al que sigue, así la tanda no se pierde.
     */
    private void dejarLugar(Libro libro, Ubicacion destino) {
        if (libro.getPosicion() == null || !libro.isEspacioAntes()) return;
        Long actual = libro.getUbicacion().getIdUbicacion();
        if (destino != null && actual.equals(destino.getIdUbicacion())) return;
        libroRepository.findFirstByUbicacion_IdUbicacionAndPosicionGreaterThanOrderByPosicionAsc(actual, libro.getPosicion())
                .ifPresent(siguiente -> siguiente.setEspacioAntes(true));
    }

    private Libro bloquearLibro(Long id) {
        return libroRepository.bloquear(id).orElseThrow(() -> new NotFoundException("Libro no encontrado"));
    }

    private boolean yaRegistrado(String clientRequestId) {
        return clientRequestId != null && eventoRepository.findByClientRequestId(clientRequestId).isPresent();
    }

    private Ubicacion buscarEstante(Long ubicacionId) {
        return ubicacionRepository.findById(ubicacionId).orElseThrow(() -> new InvalidRequestException(
                Map.of("ubicacionId", "El estante elegido ya no existe. Elegí otro.")));
    }

    /** «Lo está leyendo Luli» / «Está fuera del estante: lo tiene Luli». */
    private static String quienLoTiene(Libro libro) {
        String nombre = libro.getTenedor() != null ? libro.getTenedor().getNombre() : "alguien";
        return libro.getEstado() == EstadoLibro.LEYENDO
                ? "Lo está leyendo " + nombre
                : "Está fuera del estante: lo tiene " + nombre;
    }

    private static String estadoActual(Libro libro) {
        return libro.getEstado() == EstadoLibro.EN_ESTANTE
                ? "ahora está en " + lugar(libro.getUbicacion())
                : quienLoTiene(libro).substring(0, 1).toLowerCase() + quienLoTiene(libro).substring(1);
    }

    private static String lugar(Ubicacion u) {
        return u.lugarCompleto();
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
        dejarLugar(libro, ubicacion);
        libro.cambiarDeEstante(ubicacion);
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
