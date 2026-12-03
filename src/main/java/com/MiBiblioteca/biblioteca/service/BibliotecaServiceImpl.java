package com.MiBiblioteca.biblioteca.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.MiBiblioteca.biblioteca.entity.Biblioteca;
import com.MiBiblioteca.biblioteca.entity.Ubicacion;
import com.MiBiblioteca.biblioteca.entity.dto.BibliotecaRequest;
import com.MiBiblioteca.biblioteca.entity.dto.BibliotecaResponse;
import com.MiBiblioteca.biblioteca.enums.EstadoLibro;
import com.MiBiblioteca.biblioteca.exceptions.ConflictException;
import com.MiBiblioteca.biblioteca.exceptions.InvalidRequestException;
import com.MiBiblioteca.biblioteca.exceptions.NotFoundException;
import com.MiBiblioteca.biblioteca.repository.BibliotecaRepository;
import com.MiBiblioteca.biblioteca.repository.LibroRepository;
import com.MiBiblioteca.biblioteca.service.interfaces.BibliotecaService;
import com.MiBiblioteca.biblioteca.service.mapper.Texto;

import lombok.RequiredArgsConstructor;

/**
 * Un libro que está afuera sigue contando para su estante habitual a la hora
 * de achicar o borrar una biblioteca: así nunca se pierde el lugar al que
 * vuelve. En los recuentos que se muestran, cantidadLibros son los presentes y
 * cantidadFuera los que están con alguien.
 */
@Service
@Transactional
@RequiredArgsConstructor
public class BibliotecaServiceImpl implements BibliotecaService {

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
        ajustarEstantes(biblioteca, request.getCantidadEstantes(), Map.of());
        return mapToResponse(bibliotecaRepository.save(biblioteca), Map.of());
    }

    @Override
    public BibliotecaResponse updateBiblioteca(Long id, BibliotecaRequest request) {
        Biblioteca biblioteca = buscar(id);
        String nombre = Texto.limpiar(request.getNombre());
        validarNombreLibre(nombre, id);
        biblioteca.setNombre(nombre);

        Map<Long, Conteo> conteo = contarLibrosPorEstante();
        ajustarEstantes(biblioteca, request.getCantidadEstantes(), conteo);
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
                    + (libros == 1 ? " libro" : " libros") + ". Movelos a otra biblioteca antes de borrarla."
                    + avisoFuera(fuera));
        }
        // Los eventos del historial conservan el nombre del mueble (ON DELETE SET NULL)
        bibliotecaRepository.delete(biblioteca);
    }

    // ── Helpers ──────────────────────────────────────────────────────────────

    private void ajustarEstantes(Biblioteca biblioteca, int cantidad, Map<Long, Conteo> conteo) {
        List<Ubicacion> estantes = biblioteca.getEstantes();
        List<Ubicacion> sobrantes = estantes.stream().filter(u -> u.getEstante() > cantidad).toList();
        List<Ubicacion> conLibros = sobrantes.stream()
                .filter(u -> conteo.getOrDefault(u.getIdUbicacion(), Conteo.CERO).total() > 0)
                .sorted((a, b) -> a.getEstante().compareTo(b.getEstante()))
                .toList();
        if (!conLibros.isEmpty()) {
            String lista = conLibros.stream().map(u -> String.valueOf(u.getEstante())).collect(Collectors.joining(", "));
            long fuera = conLibros.stream().mapToLong(u -> conteo.get(u.getIdUbicacion()).fuera()).sum();
            throw new ConflictException((conLibros.size() == 1 ? "El estante " + lista + " tiene" : "Los estantes " + lista + " tienen")
                    + " libros. Movelos antes de quitar estantes." + avisoFuera(fuera));
        }
        estantes.removeAll(sobrantes);

        int maximo = estantes.stream().mapToInt(Ubicacion::getEstante).max().orElse(0);
        for (int n = maximo + 1; n <= cantidad; n++) {
            Ubicacion u = new Ubicacion();
            u.setBiblioteca(biblioteca);
            u.setEstante(n);
            estantes.add(u);
        }
    }

    private void validarNombreLibre(String nombre, Long idActual) {
        String buscado = Texto.normalizar(nombre);
        boolean repetido = bibliotecaRepository.findAll().stream()
                .anyMatch(b -> !b.getIdBiblioteca().equals(idActual) && Texto.normalizar(b.getNombre()).equals(buscado));
        if (repetido) throw new InvalidRequestException(Map.of("nombre", "Ya existe una biblioteca con ese nombre"));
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
        List<BibliotecaResponse.EstanteResponse> estantes = biblioteca.getEstantes().stream()
                .sorted((a, b) -> a.getEstante().compareTo(b.getEstante()))
                .map(u -> {
                    BibliotecaResponse.EstanteResponse e = new BibliotecaResponse.EstanteResponse();
                    e.setIdUbicacion(u.getIdUbicacion());
                    e.setEstante(u.getEstante());
                    Conteo c = conteo.getOrDefault(u.getIdUbicacion(), Conteo.CERO);
                    e.setCantidadLibros(c.presentes());
                    e.setCantidadFuera(c.fuera());
                    return e;
                })
                .toList();
        dto.setEstantes(estantes);
        dto.setCantidadLibros(estantes.stream().mapToLong(BibliotecaResponse.EstanteResponse::getCantidadLibros).sum());
        dto.setCantidadFuera(estantes.stream().mapToLong(BibliotecaResponse.EstanteResponse::getCantidadFuera).sum());
        return dto;
    }
}
