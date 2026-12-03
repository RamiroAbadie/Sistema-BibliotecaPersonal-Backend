package com.MiBiblioteca.biblioteca.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.MiBiblioteca.biblioteca.entity.Biblioteca;
import com.MiBiblioteca.biblioteca.entity.Ubicacion;
import com.MiBiblioteca.biblioteca.entity.dto.BibliotecaRequest;
import com.MiBiblioteca.biblioteca.entity.dto.BibliotecaResponse;
import com.MiBiblioteca.biblioteca.enums.EstadoLibro;
import com.MiBiblioteca.biblioteca.enums.TipoLugar;
import com.MiBiblioteca.biblioteca.exceptions.ConflictException;
import com.MiBiblioteca.biblioteca.exceptions.InvalidRequestException;
import com.MiBiblioteca.biblioteca.exceptions.NotFoundException;
import com.MiBiblioteca.biblioteca.repository.BibliotecaRepository;
import com.MiBiblioteca.biblioteca.repository.LibroRepository;
import com.MiBiblioteca.biblioteca.service.interfaces.BibliotecaService;
import com.MiBiblioteca.biblioteca.service.mapper.Texto;

import lombok.RequiredArgsConstructor;

/**
 * Lugares donde se guardan libros (bibliotecas, mesas, cajas, pilas) y la
 * forma de cada uno: sus estantes en una grilla.
 *
 * Un libro que está afuera sigue contando para su estante habitual a la hora
 * de achicar o borrar una biblioteca: así nunca se pierde el lugar al que
 * vuelve. En los recuentos que se muestran, cantidadLibros son los presentes y
 * cantidadFuera los que están con alguien.
 */
@Service
@Transactional
@RequiredArgsConstructor
public class BibliotecaServiceImpl implements BibliotecaService {

    /** Ancho en celdas de un estante de una columna clásica (más ancho que alto). */
    private static final int ANCHO_CLASICO = 2;

    private final BibliotecaRepository bibliotecaRepository;
    private final LibroRepository libroRepository;

    @Override
    @Transactional(readOnly = true)
    public List<BibliotecaResponse> getAllBibliotecas() {
        Map<Long, Conteo> conteo = contarLibrosPorEstante();
        return bibliotecaRepository.findAllByOrderByOrdenAscIdBibliotecaAsc().stream()
                .map(b -> mapToResponse(b, conteo))
                .toList();
    }

    @Override
    public BibliotecaResponse createBiblioteca(BibliotecaRequest request) {
        String nombre = Texto.limpiar(request.getNombre());
        validarNombreLibre(nombre, null);

        Biblioteca biblioteca = new Biblioteca();
        biblioteca.setNombre(nombre);
        biblioteca.setOrden(bibliotecaRepository.maxOrden() + 1);
        biblioteca.setTipo(request.getTipo() != null ? request.getTipo() : TipoLugar.BIBLIOTECA);
        biblioteca.setColor(color(request.getColor()));
        aplicarForma(biblioteca, formaPedida(biblioteca, request), Map.of());
        return mapToResponse(bibliotecaRepository.saveAndFlush(biblioteca), Map.of());
    }

    @Override
    public BibliotecaResponse updateBiblioteca(Long id, BibliotecaRequest request) {
        Biblioteca biblioteca = buscar(id);
        String nombre = Texto.limpiar(request.getNombre());
        validarNombreLibre(nombre, id);
        biblioteca.setNombre(nombre);
        if (request.getTipo() != null) biblioteca.setTipo(request.getTipo());
        biblioteca.setColor(color(request.getColor()));

        Map<Long, Conteo> conteo = contarLibrosPorEstante();
        aplicarForma(biblioteca, formaPedida(biblioteca, request), conteo);
        return mapToResponse(bibliotecaRepository.saveAndFlush(biblioteca), conteo);
    }

    @Override
    public void deleteBiblioteca(Long id) {
        Biblioteca biblioteca = buscar(id);
        Map<Long, Conteo> conteo = contarLibrosPorEstante();
        long libros = 0, fuera = 0;
        for (Ubicacion u : biblioteca.getEstantes()) {
            Conteo c = conteo.getOrDefault(u.getIdUbicacion(), Conteo.CERO);
            libros += c.total();
            fuera += c.fuera();
        }
        if (libros > 0) {
            throw new ConflictException("«" + biblioteca.getNombre() + "» tiene " + libros
                    + (libros == 1 ? " libro" : " libros") + ". Movelos a otro lugar antes de borrarlo."
                    + avisoFuera(fuera));
        }
        // Los eventos del historial conservan el nombre del mueble (ON DELETE SET NULL)
        bibliotecaRepository.delete(biblioteca);
    }

    // ── Forma del mueble ─────────────────────────────────────────────────────

    /** Un estante tal como debe quedar. id null = nuevo. */
    private record Forma(Long id, int columna, int fila, int ancho, int alto, String nombre, String color) {
        int derecha() {
            return columna + ancho;
        }

        int arriba() {
            return fila + alto;
        }

        boolean seEncimaCon(Forma o) {
            return columna < o.derecha() && o.columna < derecha() && fila < o.arriba() && o.fila < arriba();
        }
    }

    /** Lo que pidió el request, como lista de estantes completa. */
    private List<Forma> formaPedida(Biblioteca biblioteca, BibliotecaRequest request) {
        if (request.getEstantes() != null) {
            return request.getEstantes().stream()
                    .map(e -> new Forma(e.getIdUbicacion(), e.getColumna(), e.getFila(), e.getAncho(), e.getAlto(),
                            Texto.limpiar(e.getNombre()), color(e.getColor())))
                    .toList();
        }
        Integer cantidad = request.getCantidadEstantes();
        if (cantidad == null) throw new InvalidRequestException(Map.of("cantidadEstantes", "Indicá cuántos estantes tiene"));

        // Una columna: se conservan los estantes hasta ese número y se agregan arriba los que falten
        List<Forma> forma = new ArrayList<>();
        int izquierda = 0, ancho = ANCHO_CLASICO, techo = 0;
        List<Ubicacion> actuales = biblioteca.getEstantes();
        if (!actuales.isEmpty()) {
            izquierda = actuales.stream().mapToInt(Ubicacion::getColumna).min().orElse(0);
            ancho = actuales.stream().mapToInt(u -> u.getColumna() + u.getAncho()).max().orElse(ANCHO_CLASICO) - izquierda;
        }
        for (Ubicacion u : actuales) {
            if (u.getEstante() > cantidad) continue;
            forma.add(new Forma(u.getIdUbicacion(), u.getColumna(), u.getFila(), u.getAncho(), u.getAlto(), u.getNombre(), u.getColor()));
            techo = Math.max(techo, u.getFila() + u.getAlto());
        }
        while (forma.size() < cantidad) {
            forma.add(new Forma(null, izquierda, techo++, ancho, 1, null, null));
        }
        return forma;
    }

    /**
     * Deja el mueble con esa forma: valida que los estantes no se encimen, que
     * los que se conservan sean de este mueble y que los que se quitan estén
     * vacíos; corre todo para que no queden márgenes vacíos y renumera por
     * posición (1 = abajo a la izquierda). Los IDs de los que se conservan no
     * cambian, así que sus libros siguen ahí.
     */
    private void aplicarForma(Biblioteca biblioteca, List<Forma> pedida, Map<Long, Conteo> conteo) {
        if (pedida.isEmpty() || pedida.size() > BibliotecaRequest.MAX_ESTANTES) {
            throw new InvalidRequestException(Map.of("estantes", "Tiene que tener entre 1 y " + BibliotecaRequest.MAX_ESTANTES + " estantes"));
        }
        for (Forma f : pedida) {
            if (f.derecha() > BibliotecaRequest.MAX_COLUMNAS || f.arriba() > BibliotecaRequest.MAX_FILAS) {
                throw new InvalidRequestException(Map.of("estantes", "Un estante se sale del mueble"));
            }
        }
        for (int i = 0; i < pedida.size(); i++) {
            for (int j = i + 1; j < pedida.size(); j++) {
                if (pedida.get(i).seEncimaCon(pedida.get(j))) {
                    throw new InvalidRequestException(Map.of("estantes", "Hay estantes encimados: revisá la forma"));
                }
            }
        }

        Map<Long, Ubicacion> actuales = new LinkedHashMap<>();
        biblioteca.getEstantes().forEach(u -> actuales.put(u.getIdUbicacion(), u));
        Set<Long> pedidos = new HashSet<>();
        for (Forma f : pedida) {
            if (f.id() == null) continue;
            if (!actuales.containsKey(f.id()) || !pedidos.add(f.id())) {
                throw new InvalidRequestException(Map.of("estantes", "Uno de los estantes no es de este mueble. Recargá la página."));
            }
        }

        List<Ubicacion> quitados = actuales.values().stream().filter(u -> !pedidos.contains(u.getIdUbicacion())).toList();
        List<Ubicacion> conLibros = quitados.stream()
                .filter(u -> conteo.getOrDefault(u.getIdUbicacion(), Conteo.CERO).total() > 0)
                .sorted(Comparator.comparing(Ubicacion::getEstante))
                .toList();
        if (!conLibros.isEmpty()) {
            String lista = conLibros.stream().map(u -> String.valueOf(u.getEstante())).collect(Collectors.joining(", "));
            long fuera = conLibros.stream().mapToLong(u -> conteo.get(u.getIdUbicacion()).fuera()).sum();
            throw new ConflictException((conLibros.size() == 1 ? "El estante " + lista + " tiene" : "Los estantes " + lista + " tienen")
                    + " libros. Movelos antes de quitar estantes." + avisoFuera(fuera));
        }

        // Paso 1: se quitan los sobrantes y los que quedan toman números provisorios
        // (negativos) para no chocar con la restricción única al renumerar.
        List<Ubicacion> estantes = biblioteca.getEstantes();
        estantes.removeAll(quitados);
        int provisorio = -1;
        for (Ubicacion u : estantes) u.setEstante(provisorio--);
        if (biblioteca.getIdBiblioteca() != null) bibliotecaRepository.saveAndFlush(biblioteca);

        // Paso 2: posiciones finales, sin márgenes vacíos, y números por posición
        int dx = pedida.stream().mapToInt(Forma::columna).min().orElse(0);
        int dy = pedida.stream().mapToInt(Forma::fila).min().orElse(0);
        List<Forma> ordenada = pedida.stream()
                .sorted(Comparator.comparingInt(Forma::fila).thenComparingInt(Forma::columna))
                .toList();
        int numero = 1;
        for (Forma f : ordenada) {
            Ubicacion u = f.id() != null ? actuales.get(f.id()) : new Ubicacion();
            if (f.id() == null) {
                u.setBiblioteca(biblioteca);
                estantes.add(u);
            }
            u.setEstante(numero++);
            u.setColumna(f.columna() - dx);
            u.setFila(f.fila() - dy);
            u.setAncho(f.ancho());
            u.setAlto(f.alto());
            u.setNombre(f.nombre());
            u.setColor(f.color());
        }
    }

    private void validarNombreLibre(String nombre, Long idActual) {
        String buscado = Texto.normalizar(nombre);
        boolean repetido = bibliotecaRepository.findAll().stream()
                .anyMatch(b -> !b.getIdBiblioteca().equals(idActual) && Texto.normalizar(b.getNombre()).equals(buscado));
        if (repetido) throw new InvalidRequestException(Map.of("nombre", "Ya existe una biblioteca con ese nombre"));
    }

    private static String color(String valor) {
        return valor == null || valor.isBlank() ? null : valor.toUpperCase(Locale.ROOT);
    }

    private Biblioteca buscar(Long id) {
        return bibliotecaRepository.findById(id).orElseThrow(() -> new NotFoundException("Biblioteca no encontrada"));
    }

    /** Libros cuyo estante habitual es uno de estos y que ahora están afuera. */
    private static String avisoFuera(long fuera) {
        if (fuera == 0) return "";
        return fuera == 1
                ? " Uno está fuera del estante: cuando vuelva, devolvelo eligiendo otro estante."
                : " " + fuera + " están fuera del estante: cuando vuelvan, devolvelos eligiendo otro estante.";
    }

    private record Conteo(long presentes, long fuera) {
        static final Conteo CERO = new Conteo(0, 0);

        long total() {
            return presentes + fuera;
        }
    }

    private Map<Long, Conteo> contarLibrosPorEstante() {
        Map<Long, Conteo> conteo = new HashMap<>();
        for (Object[] fila : libroRepository.contarPorUbicacionYEstado()) {
            boolean presente = fila[1] == EstadoLibro.EN_ESTANTE;
            long n = (Long) fila[2];
            conteo.merge((Long) fila[0], presente ? new Conteo(n, 0) : new Conteo(0, n),
                    (a, b) -> new Conteo(a.presentes() + b.presentes(), a.fuera() + b.fuera()));
        }
        return conteo;
    }

    private BibliotecaResponse mapToResponse(Biblioteca biblioteca, Map<Long, Conteo> conteo) {
        BibliotecaResponse dto = new BibliotecaResponse();
        dto.setIdBiblioteca(biblioteca.getIdBiblioteca());
        dto.setNombre(biblioteca.getNombre());
        dto.setOrden(biblioteca.getOrden());
        dto.setTipo(biblioteca.getTipo());
        dto.setColor(biblioteca.getColor());
        List<BibliotecaResponse.EstanteResponse> estantes = biblioteca.getEstantes().stream()
                .sorted(Comparator.comparing(Ubicacion::getEstante))
                .map(u -> {
                    BibliotecaResponse.EstanteResponse e = new BibliotecaResponse.EstanteResponse();
                    e.setIdUbicacion(u.getIdUbicacion());
                    e.setEstante(u.getEstante());
                    e.setEtiqueta(u.etiqueta());
                    e.setNombre(u.getNombre());
                    e.setColor(u.getColor());
                    e.setColumna(u.getColumna());
                    e.setFila(u.getFila());
                    e.setAncho(u.getAncho());
                    e.setAlto(u.getAlto());
                    Conteo c = conteo.getOrDefault(u.getIdUbicacion(), Conteo.CERO);
                    e.setCantidadLibros(c.presentes());
                    e.setCantidadFuera(c.fuera());
                    return e;
                })
                .toList();
        dto.setEstantes(estantes);
        dto.setColumnas(estantes.stream().mapToInt(e -> e.getColumna() + e.getAncho()).max().orElse(0));
        dto.setFilas(estantes.stream().mapToInt(e -> e.getFila() + e.getAlto()).max().orElse(0));
        dto.setCantidadLibros(estantes.stream().mapToLong(BibliotecaResponse.EstanteResponse::getCantidadLibros).sum());
        dto.setCantidadFuera(estantes.stream().mapToLong(BibliotecaResponse.EstanteResponse::getCantidadFuera).sum());
        return dto;
    }
}
