package com.MiBiblioteca.biblioteca.service;

import java.net.URI;
import java.net.URISyntaxException;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.MiBiblioteca.biblioteca.entity.EtiquetaLibro;
import com.MiBiblioteca.biblioteca.entity.Libro;
import com.MiBiblioteca.biblioteca.entity.Sello;
import com.MiBiblioteca.biblioteca.entity.dto.EtiquetaResponse;
import com.MiBiblioteca.biblioteca.entity.dto.SelloRequest;
import com.MiBiblioteca.biblioteca.entity.dto.SelloResponse;
import com.MiBiblioteca.biblioteca.exceptions.InvalidRequestException;
import com.MiBiblioteca.biblioteca.exceptions.NotFoundException;
import com.MiBiblioteca.biblioteca.repository.EtiquetaLibroRepository;
import com.MiBiblioteca.biblioteca.repository.LibroRepository;
import com.MiBiblioteca.biblioteca.repository.SelloRepository;
import com.MiBiblioteca.biblioteca.service.interfaces.EtiquetaService;
import com.MiBiblioteca.biblioteca.service.mapper.Texto;

import lombok.RequiredArgsConstructor;

/**
 * Sello de la biblioteca y hoja de etiquetas QR. No registra actividad: no
 * cambia nada de los libros, solo qué etiquetas hay para imprimir.
 */
@Service
@Transactional
@RequiredArgsConstructor
public class EtiquetaServiceImpl implements EtiquetaService {

    static final SelloResponse SELLO_POR_DEFECTO =
            new SelloResponse("Mi Biblioteca", "Ex libris", "libro-abierto", null, "tinta", null);

    private final SelloRepository selloRepository;
    private final EtiquetaLibroRepository etiquetaRepository;
    private final LibroRepository libroRepository;

    // ── Sello ────────────────────────────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public SelloResponse getSello() {
        return selloRepository.findById(Sello.ID).map(EtiquetaServiceImpl::toResponse).orElse(SELLO_POR_DEFECTO);
    }

    @Override
    public SelloResponse guardarSello(SelloRequest request) {
        String direccion = normalizarDireccion(request.getDireccion());
        Sello sello = selloRepository.findById(Sello.ID).orElseGet(Sello::new);
        sello.setNombre(Texto.limpiar(request.getNombre()));
        sello.setLema(Texto.limpiar(request.getLema()));
        sello.setLogo(request.getLogo());
        String iniciales = Texto.limpiar(request.getIniciales());
        sello.setIniciales(iniciales == null ? null : iniciales.toUpperCase(Locale.ROOT));
        sello.setTinta(request.getTinta());
        sello.setDireccion(direccion);
        sello.setActualizado(Instant.now());
        return toResponse(selloRepository.save(sello));
    }

    /**
     * Solo esquema, host y puerto: el QR suma «/l/ID». Sin barra final, sin
     * rutas ni parámetros (la app se sirve desde la raíz). Vacía → null.
     */
    static String normalizarDireccion(String valor) {
        String limpia = Texto.limpiar(valor);
        if (limpia == null) return null;
        if (!limpia.contains("://")) limpia = "http://" + limpia;
        try {
            URI uri = new URI(limpia);
            String esquema = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            String ruta = uri.getRawPath() == null ? "" : uri.getRawPath();
            if (!(esquema.equals("http") || esquema.equals("https")) || uri.getHost() == null
                    || uri.getRawUserInfo() != null || uri.getRawQuery() != null || uri.getRawFragment() != null
                    || !(ruta.isEmpty() || ruta.equals("/"))) {
                throw new URISyntaxException(limpia, "no es una dirección base");
            }
            return esquema + "://" + uri.getHost().toLowerCase(Locale.ROOT) + (uri.getPort() == -1 ? "" : ":" + uri.getPort());
        } catch (URISyntaxException e) {
            throw new InvalidRequestException(Map.of("direccion",
                    "Escribí solo la dirección de la app, por ejemplo http://192.168.0.20:8080"));
        }
    }

    private static SelloResponse toResponse(Sello s) {
        return new SelloResponse(s.getNombre(), s.getLema(), s.getLogo(), s.getIniciales(), s.getTinta(), s.getDireccion());
    }

    // ── Hoja de etiquetas ────────────────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public List<EtiquetaResponse> getEtiquetas() {
        return etiquetaRepository.findAllByOrderByAgregadaAscIdLibroAsc().stream()
                .map(e -> new EtiquetaResponse(e.getIdLibro(), e.isEnHoja(), e.getAgregada(), e.getImpresa()))
                .toList();
    }

    @Override
    public List<EtiquetaResponse> agregarAHoja(List<Long> ids) {
        Map<Long, EtiquetaLibro> existentes = etiquetasDe(validarLibros(ids));
        // Mismo instante para todo el lote, desempatado por ID: quedan en el orden pedido
        Instant ahora = Instant.now();
        int i = 0;
        for (Long id : new LinkedHashSet<>(ids)) {
            EtiquetaLibro e = existentes.computeIfAbsent(id, nuevo -> {
                EtiquetaLibro et = new EtiquetaLibro();
                et.setIdLibro(nuevo);
                return et;
            });
            if (!e.isEnHoja()) {
                e.setEnHoja(true);
                e.setAgregada(ahora.plusNanos(1000L * i++));
            }
        }
        etiquetaRepository.saveAll(existentes.values());
        return getEtiquetas();
    }

    @Override
    public List<EtiquetaResponse> quitarDeHoja(Long idLibro) {
        etiquetaRepository.findById(idLibro).ifPresent(e -> {
            if (e.getImpresa() == null) {
                etiquetaRepository.delete(e);
            } else {
                e.setEnHoja(false);
                e.setAgregada(null);
            }
        });
        return getEtiquetas();
    }

    @Override
    public List<EtiquetaResponse> marcarImpresas(List<Long> ids) {
        Map<Long, EtiquetaLibro> existentes = etiquetasDe(validarLibros(ids));
        Instant ahora = Instant.now();
        for (Long id : new LinkedHashSet<>(ids)) {
            EtiquetaLibro e = existentes.computeIfAbsent(id, nuevo -> {
                EtiquetaLibro et = new EtiquetaLibro();
                et.setIdLibro(nuevo);
                return et;
            });
            e.setEnHoja(false);
            e.setAgregada(null);
            e.setImpresa(ahora);
        }
        etiquetaRepository.saveAll(existentes.values());
        return getEtiquetas();
    }

    private Set<Long> validarLibros(List<Long> ids) {
        Set<Long> pedidos = new LinkedHashSet<>(ids);
        Set<Long> encontrados = libroRepository.findAllById(pedidos).stream()
                .map(Libro::getIdLibro).collect(Collectors.toSet());
        if (encontrados.size() != pedidos.size()) {
            long faltantes = pedidos.stream().filter(id -> !encontrados.contains(id)).count();
            throw new NotFoundException(faltantes == 1
                    ? "Uno de los libros ya no existe. Actualizá la página y volvé a intentar."
                    : faltantes + " de los libros ya no existen. Actualizá la página y volvé a intentar.");
        }
        return pedidos;
    }

    private Map<Long, EtiquetaLibro> etiquetasDe(Set<Long> ids) {
        return etiquetaRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(EtiquetaLibro::getIdLibro, Function.identity()));
    }
}
