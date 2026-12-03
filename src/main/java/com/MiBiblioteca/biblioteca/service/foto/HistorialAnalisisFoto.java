package com.MiBiblioteca.biblioteca.service.foto;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.MiBiblioteca.biblioteca.config.FotoProperties;
import com.MiBiblioteca.biblioteca.entity.AnalisisFoto;
import com.MiBiblioteca.biblioteca.repository.AnalisisFotoRepository;
import com.MiBiblioteca.biblioteca.service.foto.OpenAiLibroExtractor.DatosFoto;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;

/**
 * Las últimas fotos analizadas y lo que respondió la IA ({@code app.foto.historial}).
 * Se guarda la respuesta cruda (DatosFoto), no el borrador, para recalcular la
 * coincidencia con el catálogo al retomarla. Al guardar se borran las más viejas.
 */
@Component
@RequiredArgsConstructor
public class HistorialAnalisisFoto {

    private static final Logger log = LoggerFactory.getLogger(HistorialAnalisisFoto.class);

    private final AnalisisFotoRepository repository;
    private final FotoProperties props;
    private final ObjectMapper objectMapper;

    public record Guardado(Long id, DatosFoto datos) { }

    public record Item(Long id, DatosFoto datos, Instant usado) { }

    public boolean habilitado() {
        return props.historial() > 0;
    }

    /** Busca la foto por hash y, si está, la marca como recién usada. */
    @Transactional
    public Optional<Guardado> buscarPorHash(String hash) {
        if (!habilitado()) return Optional.empty();
        return repository.findByHashFoto(hash).flatMap(a -> usar(a.getIdAnalisisFoto(), a.getDatos()));
    }

    @Transactional
    public Optional<Guardado> buscarPorId(Long id) {
        return repository.findById(id).flatMap(a -> usar(a.getIdAnalisisFoto(), a.getDatos()));
    }

    @Transactional(readOnly = true)
    public Optional<AnalisisFoto> foto(Long id) {
        return repository.findById(id);
    }

    /** Del más reciente al más viejo. Una entrada ilegible (p. ej. de otra versión) se omite. */
    @Transactional(readOnly = true)
    public List<Item> listar() {
        List<Item> out = new ArrayList<>();
        for (AnalisisFotoRepository.Resumen r : repository.findAllByOrderByUsadoDescIdAnalisisFotoDesc()) {
            leer(r.getDatos()).ifPresent(d -> out.add(new Item(r.getIdAnalisisFoto(), d, r.getUsado())));
        }
        return out;
    }

    /**
     * Guarda (o reemplaza, si la misma foto se volvió a analizar a propósito)
     * y poda el historial. Devuelve el ID, o null si está deshabilitado.
     */
    @Transactional
    public Long guardar(String hash, byte[] foto, String mime, DatosFoto datos, String modelo) {
        if (!habilitado()) return null;
        Instant ahora = Instant.now();
        AnalisisFoto a = repository.findByHashFoto(hash).orElseGet(() -> {
            AnalisisFoto n = new AnalisisFoto();
            n.setHashFoto(hash);
            n.setFoto(foto);
            n.setMime(mime);
            n.setCreado(ahora);
            return n;
        });
        a.setDatos(escribir(datos));
        a.setModelo(modelo);
        a.setUsado(ahora);
        Long id = repository.save(a).getIdAnalisisFoto();
        podar();
        return id;
    }

    @Transactional
    public boolean borrar(Long id) {
        if (!repository.existsById(id)) return false;
        repository.deleteById(id);
        return true;
    }

    private void podar() {
        List<Long> ids = repository.idsDelMasRecienteAlMasViejo();
        if (ids.size() > props.historial()) {
            repository.deleteAllByIdInBatch(ids.subList(props.historial(), ids.size()));
        }
    }

    private Optional<Guardado> usar(Long id, String json) {
        Optional<DatosFoto> datos = leer(json);
        if (datos.isEmpty()) return Optional.empty();
        repository.marcarUsado(id, Instant.now());
        return Optional.of(new Guardado(id, datos.get()));
    }

    private Optional<DatosFoto> leer(String json) {
        try {
            return Optional.of(objectMapper.readValue(json, DatosFoto.class));
        } catch (JsonProcessingException | IllegalArgumentException ex) {
            log.warn("Se ignora un análisis guardado que no se pudo leer: {}", ex.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    private String escribir(DatosFoto datos) {
        try {
            return objectMapper.writeValueAsString(datos);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("No se pudo serializar el análisis", ex);
        }
    }
}
