package com.MiBiblioteca.biblioteca.service.foto;

import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.MiBiblioteca.biblioteca.config.FotoProperties;
import com.MiBiblioteca.biblioteca.config.OpenAiProperties;
import com.MiBiblioteca.biblioteca.entity.AnalisisFoto;
import com.MiBiblioteca.biblioteca.entity.Autor;
import com.MiBiblioteca.biblioteca.entity.Editorial;
import com.MiBiblioteca.biblioteca.entity.Genero;
import com.MiBiblioteca.biblioteca.entity.Pais;
import com.MiBiblioteca.biblioteca.entity.dto.AnalisisRecienteResponse;
import com.MiBiblioteca.biblioteca.entity.dto.BorradorLibroResponse;
import com.MiBiblioteca.biblioteca.entity.dto.HistorialAnalisisResponse;
import com.MiBiblioteca.biblioteca.entity.dto.BorradorLibroResponse.Coincidencia;
import com.MiBiblioteca.biblioteca.exceptions.AnalisisFotoException;
import com.MiBiblioteca.biblioteca.exceptions.NotFoundException;
import com.MiBiblioteca.biblioteca.repository.AutorRepository;
import com.MiBiblioteca.biblioteca.repository.EditorialRepository;
import com.MiBiblioteca.biblioteca.repository.GeneroRepository;
import com.MiBiblioteca.biblioteca.repository.PaisRepository;
import com.MiBiblioteca.biblioteca.service.foto.HistorialAnalisisFoto.Guardado;
import com.MiBiblioteca.biblioteca.service.foto.OpenAiLibroExtractor.AutorFoto;
import com.MiBiblioteca.biblioteca.service.foto.OpenAiLibroExtractor.DatosFoto;
import com.MiBiblioteca.biblioteca.service.foto.OpenAiLibroExtractor.FuentePaginas;

import lombok.RequiredArgsConstructor;

/**
 * Convierte una foto en un borrador de libro. Nunca crea ni modifica libros
 * ni catálogos: solo los lee para relacionar nombres. Lo único que escribe es
 * el historial de análisis (la foto y la respuesta de la IA), para no pagar
 * dos veces el mismo análisis.
 * Sin @Transactional a propósito: no se retiene una conexión a la base
 * mientras se espera a OpenAI.
 */
@Service
@RequiredArgsConstructor
public class AnalisisFotoService {

    private static final Logger log = LoggerFactory.getLogger(AnalisisFotoService.class);

    private final OpenAiProperties openAi;
    private final FotoProperties fotoProps;
    private final OpenAiLibroExtractor extractor;
    private final AutorRepository autorRepository;
    private final EditorialRepository editorialRepository;
    private final GeneroRepository generoRepository;
    private final PaisRepository paisRepository;
    private final HistorialAnalisisFoto historial;

    /** hash de la foto → análisis que se está haciendo ahora. */
    private final ConcurrentMap<String, CompletableFuture<Guardado>> analisisEnCurso = new ConcurrentHashMap<>();

    public boolean disponible() {
        return openAi.configurado();
    }

    /**
     * Analiza la foto, salvo que esta misma foto (mismos bytes) ya esté en el
     * historial: entonces devuelve esa respuesta sin volver a llamar a la IA.
     * Con {@code forzar} se analiza de nuevo igual (y se reemplaza la guardada).
     */
    public BorradorLibroResponse analizar(MultipartFile foto, boolean forzar) {
        if (!openAi.configurado()) {
            throw new AnalisisFotoException(HttpStatus.SERVICE_UNAVAILABLE, "IA_NO_CONFIGURADA",
                    "La carga por foto no está configurada en el servidor (faltan OPENAI_API_KEY u OPENAI_MODEL). "
                            + "Podés cargar el libro manualmente.");
        }
        byte[] bytes = leer(foto);
        String mime = FotoValidator.validar(bytes, fotoProps.maxSize().toBytes());
        String hash = sha256(bytes);

        if (!forzar) {
            Optional<Guardado> previo = buscarEnHistorial(hash);
            if (previo.isPresent()) {
                log.info("Foto ya analizada: se reutiliza el análisis guardado (sin llamar a OpenAI)");
                return armarBorrador(previo.get().datos(), previo.get().id(), true);
            }
        }
        Guardado g = analizarUnaVez(hash, bytes, mime);
        return armarBorrador(g.datos(), g.id(), false);
    }

    /** Retoma un análisis del historial sin llamar a la IA. */
    public BorradorLibroResponse retomar(Long id) {
        Guardado g = historial.buscarPorId(id).orElseThrow(() -> noEncontrado());
        return armarBorrador(g.datos(), g.id(), true);
    }

    public HistorialAnalisisResponse recientes() {
        // Se cuenta antes de listar: un análisis que termina en el medio aparece en la lista
        // (se guarda antes de dejar de estar en curso) y como mucho provoca una consulta más
        int enCurso = analisisEnCurso.size();
        List<AnalisisRecienteResponse> lista = historial.listar().stream()
                .map(i -> new AnalisisRecienteResponse(i.id(), i.datos().titulo(),
                        i.datos().autores().stream().map(AutorFoto::nombre).toList(), i.datos().sinAutor(), i.usado()))
                .toList();
        return new HistorialAnalisisResponse(enCurso, lista);
    }

    public AnalisisFoto foto(Long id) {
        return historial.foto(id).orElseThrow(() -> noEncontrado());
    }

    public void borrar(Long id) {
        if (!historial.borrar(id)) throw noEncontrado();
    }

    /**
     * Si la misma foto ya se está analizando (p. ej. se canceló en el
     * navegador y se reintentó: el servidor sigue esperando a OpenAI), espera
     * ese resultado en lugar de pagar un segundo análisis.
     */
    private Guardado analizarUnaVez(String hash, byte[] bytes, String mime) {
        CompletableFuture<Guardado> nuevo = new CompletableFuture<>();
        CompletableFuture<Guardado> enCurso = analisisEnCurso.putIfAbsent(hash, nuevo);
        if (enCurso != null) {
            log.info("La misma foto ya se está analizando: se espera ese resultado (sin llamar de nuevo a OpenAI)");
            try {
                return enCurso.join();
            } catch (CompletionException ex) {
                if (ex.getCause() instanceof RuntimeException re) throw re;
                throw ex;
            }
        }
        try {
            Guardado g = consultarIa(hash, bytes, mime);
            nuevo.complete(g);
            return g;
        } catch (RuntimeException ex) {
            nuevo.completeExceptionally(ex);
            throw ex;
        } finally {
            analisisEnCurso.remove(hash, nuevo);
        }
    }

    private Guardado consultarIa(String hash, byte[] bytes, String mime) {
        DatosFoto datos = extractor.extraer(bytes, mime,
                generoRepository.findAll().stream().map(Genero::getDescripcion).sorted().toList(),
                paisRepository.findAll().stream().map(Pais::getNombre).sorted().toList());

        if (!datos.esLibro() && datos.titulo() == null && datos.autores().isEmpty()) {
            throw new AnalisisFotoException(HttpStatus.UNPROCESSABLE_ENTITY, "FOTO_SIN_LIBRO",
                    "No encontramos un libro en la foto. Probá con una foto de la tapa, el lomo o la página de créditos.");
        }
        // El análisis ya se pagó: si falla el guardado en el historial, el borrador se devuelve igual
        Long id = null;
        try {
            id = historial.guardar(hash, bytes, mime, datos, openAi.model());
        } catch (DataAccessException ex) {
            log.warn("No se pudo guardar el análisis en el historial: {}", ex.getClass().getSimpleName());
        }
        return new Guardado(id, datos);
    }

    private Optional<Guardado> buscarEnHistorial(String hash) {
        try {
            return historial.buscarPorHash(hash);
        } catch (DataAccessException ex) {
            log.warn("No se pudo consultar el historial de análisis: {}", ex.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    /** Relaciona lo leído con el catálogo actual (que puede haber cambiado desde el análisis). */
    private BorradorLibroResponse armarBorrador(DatosFoto datos, Long analisisId, boolean reutilizado) {
        List<Genero> generos = generoRepository.findAll();
        List<Pais> paises = paisRepository.findAll();
        List<Autor> autores = autorRepository.findAll();
        List<Editorial> editoriales = editorialRepository.findAll();

        List<Coincidencia> cAutores = datos.autores().stream()
                .map(a -> CatalogoMatcher.coincidir(a.nombre(), autores, Autor::getIdAutor, Autor::getNombre, Set.of())
                        .conDatos(a.sexo(), paisDelCatalogo(a.pais(), paises)))
                .toList();
        List<Coincidencia> cEditoriales = datos.editoriales().stream()
                .map(e -> CatalogoMatcher.coincidir(e.nombre(), editoriales, Editorial::getIdEditorial, Editorial::getNombre,
                        CatalogoMatcher.RELLENO_EDITORIAL)
                        .conDatos(null, paisDelCatalogo(e.pais(), paises)))
                .toList();
        // Géneros: solo los de la lista fija (tabla genero). El esquema ya lo
        // exige; esto descarta cualquier otro por las dudas, nunca se proponen nuevos.
        List<Coincidencia> cGeneros = datos.generos().stream()
                .map(n -> CatalogoMatcher.coincidir(n, generos, Genero::getIdGenero, Genero::getDescripcion, Set.of()))
                .filter(Coincidencia::exacta)
                .toList();

        List<String> advertencias = new ArrayList<>();
        if (datos.observaciones() != null) advertencias.add(datos.observaciones());
        if (!datos.esLibro()) advertencias.add("Puede que la foto no sea de un libro: revisá los datos con atención.");
        if (datos.titulo() == null) advertencias.add("No se pudo leer el título.");
        if (datos.sinAutor()) advertencias.add("Se identificó como un libro sin autor (anónimo, institucional u obra colectiva): revisalo.");
        else if (datos.autores().isEmpty()) advertencias.add("No se encontraron autores en la foto.");
        if (datos.paginas() == null) advertencias.add("No se encontró la cantidad de páginas.");
        else if (datos.paginasFuente() == FuentePaginas.INTERNET)
            advertencias.add("La cantidad de páginas se buscó en internet y puede variar según la edición: revisala.");
        if (cGeneros.isEmpty()) advertencias.add("No se encontraron géneros para este libro.");

        return new BorradorLibroResponse(datos.titulo(), datos.paginas(),
                datos.paginasFuente() == null ? null : datos.paginasFuente().name(),
                cAutores, datos.sinAutor(), cEditoriales, cGeneros, advertencias, analisisId, reutilizado);
    }

    private static NotFoundException noEncontrado() {
        return new NotFoundException("Ese análisis ya no está en el historial (se guardan solo los más recientes).");
    }

    static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex); // SHA-256 está en toda JVM
        }
    }

    /**
     * Si el país coincide exactamente con uno del catálogo (sin mayúsculas ni
     * acentos, o "España" / "Espana"), devuelve el nombre del catálogo para que
     * el formulario lo reconozca; si no, el nombre tal cual (será un país nuevo).
     */
    private static String paisDelCatalogo(String nombre, List<Pais> paises) {
        if (nombre == null) return null;
        Coincidencia c = CatalogoMatcher.coincidir(nombre, paises, Pais::getIdPais, Pais::getNombre, Set.of());
        return c.exacta() ? c.candidatos().get(0).nombre() : nombre;
    }

    private static byte[] leer(MultipartFile foto) {
        if (foto == null || foto.isEmpty()) {
            throw new AnalisisFotoException(HttpStatus.BAD_REQUEST, "FOTO_INVALIDA",
                    "No llegó ninguna foto. Elegí o sacá una foto e intentá de nuevo.");
        }
        try {
            return foto.getBytes();
        } catch (IOException ex) {
            throw new AnalisisFotoException(HttpStatus.BAD_REQUEST, "FOTO_INVALIDA",
                    "No se pudo leer la foto. Intentá subirla de nuevo.");
        }
    }
}
