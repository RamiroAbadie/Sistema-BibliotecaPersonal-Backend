package com.MiBiblioteca.biblioteca.service;

import java.text.Collator;
import java.text.Normalizer;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.MiBiblioteca.biblioteca.entity.Autor;
import com.MiBiblioteca.biblioteca.entity.Biblioteca;
import com.MiBiblioteca.biblioteca.entity.Editorial;
import com.MiBiblioteca.biblioteca.entity.Genero;
import com.MiBiblioteca.biblioteca.entity.Libro;
import com.MiBiblioteca.biblioteca.entity.Pais;
import com.MiBiblioteca.biblioteca.entity.Ubicacion;
import com.MiBiblioteca.biblioteca.entity.Usuario;
import com.MiBiblioteca.biblioteca.entity.dto.EstadisticasResponse;
import com.MiBiblioteca.biblioteca.entity.dto.EstadisticasResponse.*;
import com.MiBiblioteca.biblioteca.enums.EstadoLibro;
import com.MiBiblioteca.biblioteca.enums.Sexo;
import com.MiBiblioteca.biblioteca.enums.TipoEvento;
import com.MiBiblioteca.biblioteca.repository.BibliotecaRepository;
import com.MiBiblioteca.biblioteca.repository.DeseadoRepository;
import com.MiBiblioteca.biblioteca.repository.EventoLibroRepository;
import com.MiBiblioteca.biblioteca.repository.GeneroRepository;
import com.MiBiblioteca.biblioteca.repository.LibroRepository;
import com.MiBiblioteca.biblioteca.repository.UsuarioRepository;
import com.MiBiblioteca.biblioteca.service.interfaces.EstadisticasService;
import com.MiBiblioteca.biblioteca.service.mapper.Texto;

import lombok.RequiredArgsConstructor;

/**
 * Calcula todo en memoria a partir del catálogo completo: para una biblioteca
 * de la casa (cientos o pocos miles de libros) es una sola lectura con los
 * vínculos en lotes (default_batch_fetch_size) y unas consultas agregadas.
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class EstadisticasServiceImpl implements EstadisticasService {

    static final int TOP = 5;
    static final int MAX_NOMBRES = 20;
    static final String ALFABETO = "ABCDEFGHIJKLMNÑOPQRSTUVWXYZ";
    static final String OTRO_SIGNO = "#";

    /** [desde, hasta] de páginas, inclusive; el último no tiene tope. */
    private static final int[][] RANGOS = { { 1, 99 }, { 100, 199 }, { 200, 299 }, { 300, 499 }, { 500, -1 } };

    private static final Collator COLLATOR = collator();

    private final LibroRepository libroRepository;
    private final BibliotecaRepository bibliotecaRepository;
    private final UsuarioRepository usuarioRepository;
    private final EventoLibroRepository eventoRepository;
    private final DeseadoRepository deseadoRepository;
    private final GeneroRepository generoRepository;

    @Override
    public EstadisticasResponse getEstadisticas() {
        List<Libro> libros = libroRepository.findAll(Sort.by("idLibro"));
        Map<Long, Libro> libroPorId = libros.stream().collect(Collectors.toMap(Libro::getIdLibro, l -> l));
        List<Usuario> usuarios = usuarioRepository.findAllByOrderByOrdenAscIdUsuarioAsc();
        Map<Long, Set<Long>> leidos = leidosPorUsuario(libroPorId.keySet());

        Map<Long, Acumulado> porAutor = acumular(libros, Libro::getAutores, Autor::getIdAutor, Autor::getNombre, a -> true);
        Map<Long, Acumulado> porGenero = acumular(libros, Libro::getGeneros, Genero::getIdGenero, Genero::getDescripcion, g -> true);
        Map<Long, Acumulado> porEditorial = acumular(libros, Libro::getEditoriales, Editorial::getIdEditorial,
                Editorial::getNombre, e -> !esEditorialDeRelleno(e));
        List<PaisStat> paises = paises(libros);
        List<Biblioteca> bibliotecas = bibliotecaRepository.findAllByOrderByOrdenAscIdBibliotecaAsc();
        long generosTotales = generoRepository.count();

        Totales totales = new Totales(
                libros.size(),
                porAutor.size(),
                libros.stream().mapToLong(EstadisticasServiceImpl::paginas).sum(),
                libros.stream().filter(EstadisticasServiceImpl::tienePaginas).count(),
                paises.size(),
                porGenero.size(),
                porEditorial.size(),
                bibliotecas.size(),
                bibliotecas.stream().mapToLong(b -> b.getEstantes().size()).sum());

        return new EstadisticasResponse(
                totales,
                pendientes(libros, leidos),
                top(porAutor.values(), TOP),
                top(porGenero.values(), TOP),
                top(porEditorial.values(), TOP),
                paises,
                sexo(libros),
                largos(libros),
                muebles(bibliotecas, libros),
                afuera(libros),
                porCompletar(libros),
                familia(usuarios, leidos, libroPorId, libros),
                records(libros, libroPorId, porAutor.values(), porGenero.size(), generosTotales),
                abecedario(libros),
                deseados(libros.size()));
    }

    // ── Panorama ────────────────────────────────────────────────────────────

    private static Pendientes pendientes(List<Libro> libros, Map<Long, Set<Long>> leidos) {
        Set<Long> leidosPorAlguien = new HashSet<>();
        leidos.values().forEach(leidosPorAlguien::addAll);
        List<Libro> sinLeer = libros.stream().filter(l -> !leidosPorAlguien.contains(l.getIdLibro())).toList();
        return new Pendientes(
                libros.size() - sinLeer.size(),
                sinLeer.size(),
                sinLeer.stream().mapToLong(EstadisticasServiceImpl::paginas).sum());
    }

    /** Países conocidos de los autores; «-» o vacío no es un país. */
    private static List<PaisStat> paises(List<Libro> libros) {
        record Pa(Pais pais, Set<Long> autores, Set<Long> libros) { }
        Map<Long, Pa> porPais = new HashMap<>();
        for (Libro libro : libros) {
            for (Autor autor : libro.getAutores()) {
                Pais pais = autor.getPais();
                if (esPaisDesconocido(pais)) continue;
                Pa pa = porPais.computeIfAbsent(pais.getIdPais(), k -> new Pa(pais, new HashSet<>(), new HashSet<>()));
                pa.autores().add(autor.getIdAutor());
                pa.libros().add(libro.getIdLibro());
            }
        }
        return porPais.values().stream()
                .map(p -> new PaisStat(p.pais().getIdPais(), p.pais().getNombre(), p.autores().size(), p.libros().size()))
                .sorted(Comparator.comparingLong(PaisStat::autores).reversed()
                        .thenComparing(Comparator.comparingLong(PaisStat::libros).reversed())
                        .thenComparing(PaisStat::nombre, COLLATOR))
                .toList();
    }

    private static EstadisticasResponse.Sexo sexo(List<Libro> libros) {
        Map<Long, Autor> autores = autoresDistintos(libros);
        long autoras = autores.values().stream().filter(a -> a.getSexo() == Sexo.F).count();
        long hombres = autores.values().stream().filter(a -> a.getSexo() == Sexo.M).count();
        return new EstadisticasResponse.Sexo(
                autoras, hombres, autores.size() - autoras - hombres,
                libros.stream().filter(l -> l.getAutores().stream().anyMatch(a -> a.getSexo() == Sexo.F)).count(),
                libros.stream().filter(l -> l.getAutores().stream().anyMatch(a -> a.getSexo() == Sexo.M)).count());
    }

    private static List<Rango> largos(List<Libro> libros) {
        List<Rango> rangos = new ArrayList<>();
        for (int[] r : RANGOS) {
            int desde = r[0];
            Integer hasta = r[1] < 0 ? null : r[1];
            long cantidad = libros.stream().filter(EstadisticasServiceImpl::tienePaginas)
                    .filter(l -> l.getPaginas() >= desde && (hasta == null || l.getPaginas() <= hasta)).count();
            String etiqueta = desde == 1 ? "Menos de " + (hasta + 1)
                    : hasta == null ? desde + " o más"
                    : desde + " a " + hasta;
            rangos.add(new Rango(etiqueta, desde, hasta, cantidad));
        }
        return rangos;
    }

    private static List<MuebleStat> muebles(List<Biblioteca> bibliotecas, List<Libro> libros) {
        Map<Long, Long> porEstante = libros.stream()
                .collect(Collectors.groupingBy(l -> l.getUbicacion().getIdUbicacion(), Collectors.counting()));
        Map<Long, Long> fueraPorEstante = libros.stream().filter(EstadisticasServiceImpl::estaAfuera)
                .collect(Collectors.groupingBy(l -> l.getUbicacion().getIdUbicacion(), Collectors.counting()));
        List<MuebleStat> muebles = new ArrayList<>();
        for (Biblioteca b : bibliotecas) {
            long total = 0, fuera = 0;
            int vacios = 0;
            Ubicacion masLleno = null;
            long maximo = 0;
            for (Ubicacion u : b.getEstantes()) {
                long n = porEstante.getOrDefault(u.getIdUbicacion(), 0L);
                total += n;
                fuera += fueraPorEstante.getOrDefault(u.getIdUbicacion(), 0L);
                if (n == 0) vacios++;
                if (n > maximo) { maximo = n; masLleno = u; }
            }
            muebles.add(new MuebleStat(b.getIdBiblioteca(), b.getNombre(), b.getTipo(), b.getColor(), total, fuera,
                    b.getEstantes().size(), vacios,
                    masLleno == null ? null : new EstanteStat(masLleno.getIdUbicacion(), masLleno.etiqueta(), maximo)));
        }
        return muebles;
    }

    private static Afuera afuera(List<Libro> libros) {
        List<Libro> afuera = libros.stream().filter(EstadisticasServiceImpl::estaAfuera).toList();
        LibroAfuera masAntiguo = afuera.stream()
                .min(Comparator.comparing(Libro::getFueraDesde, Comparator.nullsLast(Comparator.<Instant>naturalOrder()))
                        .thenComparing(Libro::getIdLibro))
                .map(l -> new LibroAfuera(l.getIdLibro(), l.getTitulo(), l.getEstado(),
                        l.getTenedor() == null ? null : persona(l.getTenedor()), l.getFueraDesde()))
                .orElse(null);
        return new Afuera(
                afuera.size(),
                afuera.stream().filter(l -> l.getEstado() == EstadoLibro.LEYENDO).count(),
                afuera.stream().filter(l -> l.getEstado() == EstadoLibro.FUERA).count(),
                masAntiguo);
    }

    private static PorCompletar porCompletar(List<Libro> libros) {
        Collection<Autor> autores = autoresDistintos(libros).values();
        return new PorCompletar(
                libros.stream().filter(l -> !tienePaginas(l)).count(),
                libros.stream().filter(l -> l.getGeneros().isEmpty()).count(),
                libros.stream().filter(l -> l.getEditoriales().stream().allMatch(EstadisticasServiceImpl::esEditorialDeRelleno)).count(),
                nombres(autores.stream().filter(a -> esPaisDesconocido(a.getPais())).toList()),
                nombres(autores.stream().filter(a -> a.getSexo() == null).toList()));
    }

    private static Nombres nombres(List<Autor> autores) {
        List<Nombre> nombres = autores.stream()
                .sorted(Comparator.comparing(Autor::getNombre, COLLATOR))
                .limit(MAX_NOMBRES)
                .map(a -> new Nombre(a.getIdAutor(), a.getNombre()))
                .toList();
        return new Nombres(autores.size(), nombres);
    }

    // ── Familia ─────────────────────────────────────────────────────────────

    private Familia familia(List<Usuario> usuarios, Map<Long, Set<Long>> leidos, Map<Long, Libro> libroPorId, List<Libro> libros) {
        Map<Long, Long> deseados = conteo(deseadoRepository.contarPorUsuario());
        Map<Long, Long> movimientos = conteo(eventoRepository.contarPorActor());
        Map<Long, Long> lecturas = conteo(eventoRepository.contarLecturasPorTenedor());
        Map<Long, Long> tieneAhora = libros.stream().filter(l -> estaAfuera(l) && l.getTenedor() != null)
                .collect(Collectors.groupingBy(l -> l.getTenedor().getIdUsuario(), Collectors.counting()));

        List<PerfilStat> perfiles = new ArrayList<>();
        for (Usuario u : usuarios) {
            List<Libro> suyos = leidos.getOrDefault(u.getIdUsuario(), Set.of()).stream()
                    .map(libroPorId::get).sorted(Comparator.comparing(Libro::getIdLibro)).toList();
            Long id = u.getIdUsuario();
            perfiles.add(new PerfilStat(id, u.getNombre(), u.getAvatar(),
                    suyos.size(),
                    suyos.stream().mapToLong(EstadisticasServiceImpl::paginas).sum(),
                    deseados.getOrDefault(id, 0L),
                    movimientos.getOrDefault(id, 0L),
                    lecturas.getOrDefault(id, 0L),
                    tieneAhora.getOrDefault(id, 0L),
                    primero(acumular(suyos, Libro::getAutores, Autor::getIdAutor, Autor::getNombre, a -> true).values()),
                    primero(acumular(suyos, Libro::getGeneros, Genero::getIdGenero, Genero::getDescripcion, g -> true).values())));
        }
        return new Familia(perfiles, compatibilidad(usuarios, leidos), masLeido(usuarios, leidos, libroPorId));
    }

    /** Cada par de perfiles que leyó algo: libros en común sobre todos los que leyó alguno de los dos. */
    private static List<Compatibilidad> compatibilidad(List<Usuario> usuarios, Map<Long, Set<Long>> leidos) {
        List<Usuario> lectores = usuarios.stream().filter(u -> !leidos.getOrDefault(u.getIdUsuario(), Set.of()).isEmpty()).toList();
        List<Compatibilidad> pares = new ArrayList<>();
        for (int i = 0; i < lectores.size(); i++) {
            for (int j = i + 1; j < lectores.size(); j++) {
                Set<Long> a = leidos.get(lectores.get(i).getIdUsuario());
                Set<Long> b = leidos.get(lectores.get(j).getIdUsuario());
                long comun = a.stream().filter(b::contains).count();
                long union = a.size() + b.size() - comun;
                pares.add(new Compatibilidad(persona(lectores.get(i)), persona(lectores.get(j)), comun,
                        (int) Math.round(100.0 * comun / union)));
            }
        }
        pares.sort(Comparator.comparingInt(Compatibilidad::porcentaje).reversed()
                .thenComparing(Comparator.comparingLong(Compatibilidad::enComun).reversed()));
        return pares;
    }

    private static LibroLeido masLeido(List<Usuario> usuarios, Map<Long, Set<Long>> leidos, Map<Long, Libro> libroPorId) {
        Map<Long, List<Persona>> lectores = new HashMap<>();
        for (Usuario u : usuarios) {
            for (Long idLibro : leidos.getOrDefault(u.getIdUsuario(), Set.of())) {
                lectores.computeIfAbsent(idLibro, k -> new ArrayList<>()).add(persona(u));
            }
        }
        return lectores.entrySet().stream()
                .max(Comparator.<Map.Entry<Long, List<Persona>>>comparingInt(e -> e.getValue().size())
                        .thenComparing(e -> paginas(libroPorId.get(e.getKey())))
                        .thenComparing(Map.Entry::getKey, Comparator.reverseOrder()))
                .map(e -> new LibroLeido(e.getKey(), libroPorId.get(e.getKey()).getTitulo(), e.getValue()))
                .orElse(null);
    }

    // ── Récords y curiosidades ──────────────────────────────────────────────

    private Records records(List<Libro> libros, Map<Long, Libro> libroPorId, Collection<Acumulado> autores,
                            long generosUsados, long generosTotales) {
        List<Libro> conPaginas = libros.stream().filter(EstadisticasServiceImpl::tienePaginas).toList();
        // Ante un empate gana el primero que se cargó
        Libro ladrillo = conPaginas.stream()
                .max(Comparator.comparingInt(Libro::getPaginas).thenComparing(Libro::getIdLibro, Comparator.reverseOrder())).orElse(null);
        Libro folleto = conPaginas.stream()
                .min(Comparator.comparingInt(Libro::getPaginas).thenComparing(Libro::getIdLibro)).orElse(null);
        Comparator<Libro> porLargoDeTitulo = Comparator.comparingInt(l -> largo(l.getTitulo()));
        Libro tituloLargo = libros.stream()
                .max(porLargoDeTitulo.thenComparing(Libro::getIdLibro, Comparator.reverseOrder())).orElse(null);
        Libro tituloCorto = libros.stream()
                .min(porLargoDeTitulo.thenComparing(Libro::getIdLibro)).orElse(null);
        Acumulado fiel = autores.stream().filter(a -> a.paginas > 0)
                .max(Comparator.comparingLong((Acumulado a) -> a.paginas).thenComparing(a -> a.nombre, COLLATOR.reversed()))
                .orElse(null);

        Map<Long, Long> mudanzas = new HashMap<>();
        Map<Long, Long> salidas = new HashMap<>();
        for (Object[] fila : eventoRepository.contarPorLibroYTipo()) {
            Long idLibro = (Long) fila[0];
            TipoEvento tipo = (TipoEvento) fila[1];
            long n = (Long) fila[2];
            if (tipo == TipoEvento.MOVIDO) mudanzas.merge(idLibro, n, Long::sum);
            if (tipo == TipoEvento.LEYENDO || tipo == TipoEvento.FUERA) salidas.merge(idLibro, n, Long::sum);
        }

        return new Records(
                ref(ladrillo),
                folleto == ladrillo ? null : ref(folleto),
                ref(tituloLargo),
                tituloCorto == tituloLargo ? null : ref(tituloCorto),
                fiel == null ? null : fiel.ranking(),
                elQueMas(mudanzas, libroPorId),
                elQueMas(salidas, libroPorId),
                Math.max(0, generosTotales - generosUsados),
                generosTotales);
    }

    private static LibroVeces elQueMas(Map<Long, Long> veces, Map<Long, Libro> libroPorId) {
        return veces.entrySet().stream()
                .filter(e -> libroPorId.containsKey(e.getKey()))
                .max(Map.Entry.<Long, Long>comparingByValue().thenComparing(Map.Entry::getKey, Comparator.reverseOrder()))
                .map(e -> new LibroVeces(e.getKey(), libroPorId.get(e.getKey()).getTitulo(), e.getValue()))
                .orElse(null);
    }

    private static List<LetraStat> abecedario(List<Libro> libros) {
        Map<String, Long> porLetra = libros.stream()
                .collect(Collectors.groupingBy(l -> inicial(l.getTitulo()), Collectors.counting()));
        List<LetraStat> letras = new ArrayList<>();
        ALFABETO.codePoints().mapToObj(Character::toString)
                .forEach(letra -> letras.add(new LetraStat(letra, porLetra.getOrDefault(letra, 0L))));
        long otros = porLetra.getOrDefault(OTRO_SIGNO, 0L);
        if (otros > 0) letras.add(new LetraStat(OTRO_SIGNO, otros));
        return letras;
    }

    /** La letra con la que empieza un título, sin acentos («Ñ» es su propia letra); «#» si empieza con otra cosa. */
    static String inicial(String titulo) {
        String t = titulo == null ? "" : titulo.strip();
        int i = 0;
        // Se saltean comillas, signos de apertura y similares: «¿Quién…?» va con la Q
        while (i < t.length() && !Character.isLetterOrDigit(t.codePointAt(i))) i += Character.charCount(t.codePointAt(i));
        if (i >= t.length()) return OTRO_SIGNO;
        String primera = new String(Character.toChars(t.codePointAt(i))).toUpperCase(Locale.ROOT);
        if (primera.equals("Ñ")) return "Ñ";
        String base = Normalizer.normalize(primera, Normalizer.Form.NFD).substring(0, 1);
        return base.length() == 1 && base.charAt(0) >= 'A' && base.charAt(0) <= 'Z' ? base : OTRO_SIGNO;
    }

    private Deseados deseados(long libros) {
        long total = deseadoRepository.count();
        return new Deseados(total, libros == 0 ? 0 : (int) Math.round(100.0 * total / libros));
    }

    // ── Apoyo ───────────────────────────────────────────────────────────────

    /** Libros y páginas por autor, género o editorial (cada libro cuenta una vez por cada uno). */
    private static <T> Map<Long, Acumulado> acumular(Collection<Libro> libros, Function<Libro, List<T>> relacion,
                                                     Function<T, Long> id, Function<T, String> nombre, Predicate<T> incluir) {
        Map<Long, Acumulado> acumulados = new LinkedHashMap<>();
        for (Libro libro : libros) {
            Set<Long> vistos = new HashSet<>();
            for (T t : relacion.apply(libro)) {
                if (!incluir.test(t) || !vistos.add(id.apply(t))) continue;
                acumulados.computeIfAbsent(id.apply(t), k -> new Acumulado(k, nombre.apply(t))).sumar(libro);
            }
        }
        return acumulados;
    }

    private static final Comparator<Acumulado> MAS_LIBROS = Comparator.comparingLong((Acumulado a) -> a.libros).reversed()
            .thenComparing(Comparator.comparingLong((Acumulado a) -> a.paginas).reversed())
            .thenComparing(a -> a.nombre, COLLATOR);

    private static List<Ranking> top(Collection<Acumulado> acumulados, int n) {
        return acumulados.stream().sorted(MAS_LIBROS).limit(n).map(Acumulado::ranking).toList();
    }

    private static Ranking primero(Collection<Acumulado> acumulados) {
        return acumulados.stream().sorted(MAS_LIBROS).findFirst().map(Acumulado::ranking).orElse(null);
    }

    private static final class Acumulado {
        final Long id;
        final String nombre;
        long libros;
        long paginas;

        Acumulado(Long id, String nombre) {
            this.id = id;
            this.nombre = nombre;
        }

        void sumar(Libro libro) {
            libros++;
            paginas += paginas(libro);
        }

        Ranking ranking() {
            return new Ranking(id, nombre, libros, paginas);
        }
    }

    private Map<Long, Set<Long>> leidosPorUsuario(Set<Long> librosExistentes) {
        Map<Long, Set<Long>> leidos = new HashMap<>();
        for (Object[] par : usuarioRepository.paresLeidos()) {
            Long idLibro = ((Number) par[1]).longValue();
            if (!librosExistentes.contains(idLibro)) continue;
            leidos.computeIfAbsent(((Number) par[0]).longValue(), k -> new HashSet<>()).add(idLibro);
        }
        return leidos;
    }

    private static Map<Long, Long> conteo(List<Object[]> filas) {
        return filas.stream().collect(Collectors.toMap(f -> (Long) f[0], f -> (Long) f[1]));
    }

    private static Map<Long, Autor> autoresDistintos(List<Libro> libros) {
        Map<Long, Autor> autores = new LinkedHashMap<>();
        libros.forEach(l -> l.getAutores().forEach(a -> autores.putIfAbsent(a.getIdAutor(), a)));
        return autores;
    }

    private static Persona persona(Usuario u) {
        return new Persona(u.getIdUsuario(), u.getNombre(), u.getAvatar());
    }

    private static LibroRef ref(Libro l) {
        return l == null ? null : new LibroRef(l.getIdLibro(), l.getTitulo(), l.getPaginas());
    }

    private static boolean tienePaginas(Libro l) {
        return l.getPaginas() != null && l.getPaginas() > 0;
    }

    private static long paginas(Libro l) {
        return tienePaginas(l) ? l.getPaginas() : 0;
    }

    private static boolean estaAfuera(Libro l) {
        return l.getEstado() != EstadoLibro.EN_ESTANTE;
    }

    private static int largo(String titulo) {
        return titulo == null ? 0 : titulo.strip().codePointCount(0, titulo.strip().length());
    }

    /** El país de relleno («-») de los datos viejos o cualquier nombre sin letras ni números. */
    static boolean esPaisDesconocido(Pais pais) {
        return pais == null || Texto.normalizar(pais.getNombre()).isEmpty();
    }

    /** «Sin editorial» (relleno de los datos viejos) no es una editorial. */
    static boolean esEditorialDeRelleno(Editorial editorial) {
        String n = Texto.normalizar(editorial.getNombre());
        return n.isEmpty() || n.equals("sin editorial");
    }

    private static Collator collator() {
        Collator c = Collator.getInstance(Locale.of("es"));
        c.setStrength(Collator.PRIMARY);
        return c;
    }
}
