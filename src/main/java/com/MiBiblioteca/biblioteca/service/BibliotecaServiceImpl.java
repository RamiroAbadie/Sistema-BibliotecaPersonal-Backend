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
import com.MiBiblioteca.biblioteca.exceptions.ConflictException;
import com.MiBiblioteca.biblioteca.exceptions.InvalidRequestException;
import com.MiBiblioteca.biblioteca.exceptions.NotFoundException;
import com.MiBiblioteca.biblioteca.repository.BibliotecaRepository;
import com.MiBiblioteca.biblioteca.repository.LibroRepository;
import com.MiBiblioteca.biblioteca.service.interfaces.BibliotecaService;
import com.MiBiblioteca.biblioteca.service.mapper.Texto;

import lombok.RequiredArgsConstructor;

@Service
@Transactional
@RequiredArgsConstructor
public class BibliotecaServiceImpl implements BibliotecaService {

    private final BibliotecaRepository bibliotecaRepository;
    private final LibroRepository libroRepository;

    @Override
    @Transactional(readOnly = true)
    public List<BibliotecaResponse> getAllBibliotecas() {
        Map<Long, Long> conteo = contarLibrosPorEstante();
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

        Map<Long, Long> conteo = contarLibrosPorEstante();
        ajustarEstantes(biblioteca, request.getCantidadEstantes(), conteo);
        return mapToResponse(bibliotecaRepository.saveAndFlush(biblioteca), conteo);
    }

    @Override
    public void deleteBiblioteca(Long id) {
        Biblioteca biblioteca = buscar(id);
        List<Long> ids = biblioteca.getEstantes().stream().map(Ubicacion::getIdUbicacion).toList();
        long libros = ids.isEmpty() ? 0 : libroRepository.countByUbicacion_IdUbicacionIn(ids);
        if (libros > 0) {
            throw new ConflictException("«" + biblioteca.getNombre() + "» tiene " + libros
                    + (libros == 1 ? " libro" : " libros") + ". Movelos a otra biblioteca antes de borrarla.");
        }
        bibliotecaRepository.delete(biblioteca);
    }

    // ── Helpers ──────────────────────────────────────────────────────────────

    private void ajustarEstantes(Biblioteca biblioteca, int cantidad, Map<Long, Long> conteo) {
        List<Ubicacion> estantes = biblioteca.getEstantes();
        List<Ubicacion> sobrantes = estantes.stream().filter(u -> u.getEstante() > cantidad).toList();
        List<Integer> conLibros = sobrantes.stream()
                .filter(u -> conteo.getOrDefault(u.getIdUbicacion(), 0L) > 0)
                .map(Ubicacion::getEstante)
                .sorted()
                .toList();
        if (!conLibros.isEmpty()) {
            String lista = conLibros.stream().map(String::valueOf).collect(Collectors.joining(", "));
            throw new ConflictException((conLibros.size() == 1 ? "El estante " + lista + " tiene" : "Los estantes " + lista + " tienen")
                    + " libros. Movelos antes de quitar estantes.");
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

    private Map<Long, Long> contarLibrosPorEstante() {
        Map<Long, Long> conteo = new HashMap<>();
        for (Object[] fila : libroRepository.contarPorUbicacion()) conteo.put((Long) fila[0], (Long) fila[1]);
        return conteo;
    }

    private BibliotecaResponse mapToResponse(Biblioteca biblioteca, Map<Long, Long> conteo) {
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
                    e.setCantidadLibros(conteo.getOrDefault(u.getIdUbicacion(), 0L));
                    return e;
                })
                .toList();
        dto.setEstantes(estantes);
        dto.setCantidadLibros(estantes.stream().mapToLong(BibliotecaResponse.EstanteResponse::getCantidadLibros).sum());
        return dto;
    }
}
