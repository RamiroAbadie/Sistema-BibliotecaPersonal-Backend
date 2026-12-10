package com.MiBiblioteca.biblioteca.service.foto;

import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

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
import com.MiBiblioteca.biblioteca.entity.dto.AnalisisFallidoResponse;
import com.MiBiblioteca.biblioteca.entity.dto.AnalisisRecienteResponse;
import com.MiBiblioteca.biblioteca.entity.dto.BorradorLibroResponse;
import com.MiBiblioteca.biblioteca.entity.dto.FotoEncoladaResponse;
import com.MiBiblioteca.biblioteca.entity.dto.FotoEncoladaResponse.Estado;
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

import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;

/**
 * Convierte una foto en un borrador de libro. Nunca crea ni modifica libros
 * ni catálogos: solo los lee para relacionar nombres. Lo único que escribe es
 * el historial de análisis (la foto y la respuesta de la IA), para no pagar
 * dos veces el mismo análisis.
 * Sin @Transactional a propósito: no se retiene una conexión a la base
 * mientras se espera a OpenAI.
 *
 * Varias fotos a la vez: {@link #encolar} responde enseguida y la foto se
 * analiza en segundo plano, hasta {@code app.foto.simultaneos} a la vez. Cada
 * una es la misma consulta que una foto sola (misma calidad); el resultado
 * queda en el historial, que funciona como la cola de libros por revisar.
 * Las que fallan quedan en memoria para reintentarlas o descartarlas (se
 * pierden si el servidor se reinicia, igual que las que esperaban su turno).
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

    /** Tope de lo que ocupan en memoria las fotos esperando su turno. */
    static final long MAX_BYTES_EN_COLA = 200L * 1024 * 1024;

    /** hash de la foto → análisis que se está haciendo ahora o espera en la cola. */
    private final ConcurrentMap<String, CompletableFuture<Guardado>> analisisEnCurso = new ConcurrentHashMap<>();
    private final AtomicLong bytesEnCola = new AtomicLong();

    /** Fotos de la cola que fallaron, por id (las más viejas primero). */
    private final Map<String, Fallido> fallidos = new LinkedHashMap<>();

    private volatile ThreadPoolExecutor cola;

    /** Una foto de la cola que no se pudo analizar: se guarda para reintentarla sin volver a subirla. */
    public record Fallido(String id, String hash, byte[] foto, String mime, Instant recibida, String code,
                          String message, Instant fecha) { }

    public boolean disponible() {
        return openAi.configurado();
    }

    /**
     * Analiza la foto, salvo que esta misma foto (mismos bytes) ya esté en el
     * historial: entonces devuelve esa respuesta sin volver a llamar a la IA.
     * Con {@code forzar} se analiza de nuevo igual (y se reemplaza la guardada).
     */
    public BorradorLibroResponse analizar(MultipartFile foto, boolean forzar) {
        requerirConfigurado();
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

    /**
     * Suma la foto a la cola y responde enseguida: el análisis sigue en el
     * servidor aunque se cierre el navegador. La misma foto (mismos bytes) no se
     * paga dos veces: si ya está en el historial o en la cola, no se agrega.
     */
    public FotoEncoladaResponse encolar(MultipartFile foto) {
        requerirConfigurado();
        if (!historial.habilitado()) {
            throw new AnalisisFotoException(HttpStatus.CONFLICT, "COLA_SIN_HISTORIAL",
                    "Para analizar varias fotos a la vez hace falta el historial de análisis (FOTO_HISTORIAL mayor a 0). "
                            + "Analizá las fotos de a una.");
        }
        byte[] bytes = leer(foto);
        String mime = FotoValidator.validar(bytes, fotoProps.maxSize().toBytes());
        String hash = sha256(bytes);

        Optional<Guardado> previo = buscarEnHistorial(hash);
        if (previo.isPresent()) {
            quitarFallidos(hash);
            return new FotoEncoladaResponse(Estado.YA_ANALIZADA, previo.get().id());
        }
        return new FotoEncoladaResponse(lanzar(hash, bytes, mime, Instant.now()) ? Estado.EN_COLA : Estado.EN_CURSO, null);
    }

    /** Vuelve a poner en la cola una foto que falló (sin subirla de nuevo). */
    public FotoEncoladaResponse reintentarFallido(String id) {
        requerirConfigurado();
        Fallido f;
        synchronized (fallidos) {
            f = fallidos.get(id);
        }
        if (f == null) throw fallidoNoEncontrado();
        boolean nuevo = lanzar(f.hash(), f.foto(), f.mime(), f.recibida());
        return new FotoEncoladaResponse(nuevo ? Estado.EN_COLA : Estado.EN_CURSO, null);
    }

    public Fallido fallido(String id) {
        synchronized (fallidos) {
            Fallido f = fallidos.get(id);
            if (f == null) throw fallidoNoEncontrado();
            return f;
        }
    }

    public void descartarFallido(String id) {
        synchronized (fallidos) {
            if (fallidos.remove(id) == null) throw fallidoNoEncontrado();
        }
    }

    @PreDestroy
    void detener() {
        ThreadPoolExecutor c = cola;
        if (c != null) c.shutdownNow();
    }

    /** Retoma un análisis del historial sin llamar a la IA. */
    public BorradorLibroResponse retomar(Long id) {
        Guardado g = historial.buscarPorId(id).orElseThrow(() -> noEncontrado());
        return armarBorrador(g.datos(), g.id(), true);
    }

    public HistorialAnalisisResponse recientes() {
        // Se cuenta antes de listar: un análisis que termina en el medio aparece en la lista
        // (se guarda antes de dejar de estar en curso) y como mucho provoca una consulta más
        // Lo mismo con los fallidos: se registran antes de dejar de estar en curso
        int enCurso = analisisEnCurso.size();
        List<AnalisisFallidoResponse> conError;
        synchronized (fallidos) {
            conError = fallidos.values().stream()
                    .map(f -> new AnalisisFallidoResponse(f.id(), f.code(), f.message(), f.fecha()))
                    .toList();
        }
        List<AnalisisRecienteResponse> lista = historial.listar().stream()
                .map(i -> new AnalisisRecienteResponse(i.id(), i.datos().titulo(),
                        i.datos().autores().stream().map(AutorFoto::nombre).toList(), i.datos().sinAutor(), i.usado(),
                        i.idLibro()))
                .toList();
        return new HistorialAnalisisResponse(enCurso, lista, conError);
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
            Guardado g = consultarIa(hash, bytes, mime, Instant.now());
            nuevo.complete(g);
            return g;
        } catch (RuntimeException ex) {
            nuevo.completeExceptionally(ex);
            throw ex;
        } finally {
            analisisEnCurso.remove(hash, nuevo);
        }
    }

    // ── Cola ─────────────────────────────────────────────────────────────────

    /**
     * Pone la foto en la cola, salvo que ya esté en curso (devuelve false).
     * Tope: las que se analizan más las ya analizadas sin revisar no pasan de
     * lo que entra en el historial. Si no, al podarlo se borrarían análisis
     * pagados y todavía sin revisar (p. ej. se sube un estante, no se revisa,
     * y se sube otro). También hay un tope de bytes esperando en memoria.
     */
    private boolean lanzar(String hash, byte[] bytes, String mime, Instant recibida) {
        if (analisisEnCurso.containsKey(hash)) return false;
        int max = Math.max(1, fotoProps.historial());
        int enCurso = analisisEnCurso.size();
        long sinRevisar = contarSinRevisar();
        if (enCurso + sinRevisar >= max) {
            throw new AnalisisFotoException(HttpStatus.TOO_MANY_REQUESTS, "COLA_LLENA",
                    "Ya hay " + (enCurso + sinRevisar) + " fotos sin revisar o analizándose, y entran " + max
                            + ". Revisá y guardá algunas (o quitá las que no necesites) antes de subir más.");
        }
        if (bytesEnCola.get() + bytes.length > MAX_BYTES_EN_COLA) {
            throw new AnalisisFotoException(HttpStatus.TOO_MANY_REQUESTS, "COLA_LLENA",
                    "Ya hay " + enCurso + " fotos analizándose. Esperá a que terminen algunas y subí el resto.");
        }
        CompletableFuture<Guardado> nuevo = new CompletableFuture<>();
        if (analisisEnCurso.putIfAbsent(hash, nuevo) != null) return false;
        quitarFallidos(hash);
        bytesEnCola.addAndGet(bytes.length);
        try {
            ejecutor().execute(() -> procesarEnCola(hash, bytes, mime, recibida, nuevo));
        } catch (RejectedExecutionException ex) {
            bytesEnCola.addAndGet(-bytes.length);
            analisisEnCurso.remove(hash, nuevo);
            throw new AnalisisFotoException(HttpStatus.SERVICE_UNAVAILABLE, "IA_ERROR",
                    "El servidor se está reiniciando. Probá de nuevo en un momento.");
        }
        return true;
    }

    private long contarSinRevisar() {
        try {
            return historial.pendientes();
        } catch (DataAccessException ex) {
            log.warn("No se pudo contar los análisis sin revisar: {}", ex.getClass().getSimpleName());
            return 0;
        }
    }

    private void procesarEnCola(String hash, byte[] bytes, String mime, Instant recibida,
                                CompletableFuture<Guardado> nuevo) {
        try {
            Guardado g = consultarConReintentos(hash, bytes, mime, recibida);
            nuevo.complete(g);
        } catch (AnalisisFotoException ex) {
            registrarFallido(hash, bytes, mime, recibida, ex.getCode(), ex.getMessage());
            nuevo.completeExceptionally(ex);
        } catch (RuntimeException ex) {
            log.warn("Falló el análisis de una foto de la cola: {}", ex.getClass().getSimpleName());
            registrarFallido(hash, bytes, mime, recibida, "IA_ERROR",
                    "No se pudo analizar esta foto. Reintentá o cargá el libro manualmente.");
            nuevo.completeExceptionally(ex);
        } finally {
            bytesEnCola.addAndGet(-bytes.length);
            analisisEnCurso.remove(hash, nuevo);
        }
    }

    /**
     * Si OpenAI está saturado (típico con varias fotos a la vez: límite de
     * solicitudes por minuto) o sin conexión, el pedido no se procesó: se
     * espera y se reintenta solo, dos veces. Un tiempo agotado no se reintenta
     * solo porque OpenAI pudo haberlo cobrado.
     */
    private Guardado consultarConReintentos(String hash, byte[] bytes, String mime, Instant recibida) {
        Duration espera = fotoProps.esperaReintento();
        for (int intento = 0; ; intento++) {
            try {
                return consultarIa(hash, bytes, mime, recibida);
            } catch (AnalisisFotoException ex) {
                if (!ex.isTransitorio() || intento == 2) throw ex;
                log.info("OpenAI no pudo atender una foto de la cola ({}): se reintenta en {} ms",
                        ex.getCode(), espera.toMillis());
                try {
                    Thread.sleep(espera.toMillis());
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw ex;
                }
                espera = espera.multipliedBy(3);
            }
        }
    }

    private void registrarFallido(String hash, byte[] bytes, String mime, Instant recibida, String code, String message) {
        synchronized (fallidos) {
            fallidos.values().removeIf(f -> f.hash().equals(hash));
            String id = UUID.randomUUID().toString();
            fallidos.put(id, new Fallido(id, hash, bytes, mime, recibida, code, message, Instant.now()));
            // Acotado como el historial: no se acumulan fotos en memoria para siempre
            while (fallidos.size() > Math.max(1, fotoProps.historial())) {
                fallidos.remove(fallidos.keySet().iterator().next());
            }
        }
    }

    private void quitarFallidos(String hash) {
        synchronized (fallidos) {
            fallidos.values().removeIf(f -> f.hash().equals(hash));
        }
    }

    private ThreadPoolExecutor ejecutor() {
        ThreadPoolExecutor c = cola;
        if (c == null) {
            synchronized (this) {
                c = cola;
                if (c == null) {
                    int n = fotoProps.simultaneos();
                    AtomicInteger numero = new AtomicInteger();
                    c = new ThreadPoolExecutor(n, n, 60, TimeUnit.SECONDS, new LinkedBlockingQueue<>(), r -> {
                        Thread t = new Thread(r, "analisis-foto-" + numero.incrementAndGet());
                        t.setDaemon(true);
                        return t;
                    });
                    c.allowCoreThreadTimeOut(true);
                    cola = c;
                }
            }
        }
        return c;
    }

    // ── IA ───────────────────────────────────────────────────────────────────

    private Guardado consultarIa(String hash, byte[] bytes, String mime, Instant recibida) {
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
            id = historial.guardar(hash, bytes, mime, datos, openAi.model(), recibida);
        } catch (DataAccessException ex) {
            log.warn("No se pudo guardar el análisis en el historial: {}", ex.getClass().getSimpleName());
        }
        quitarFallidos(hash); // si había fallado en la cola y después se analizó de a una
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

    private void requerirConfigurado() {
        if (!openAi.configurado()) {
            throw new AnalisisFotoException(HttpStatus.SERVICE_UNAVAILABLE, "IA_NO_CONFIGURADA",
                    "La carga por foto no está configurada en el servidor (faltan OPENAI_API_KEY u OPENAI_MODEL). "
                            + "Podés cargar el libro manualmente.");
        }
    }

    private static NotFoundException fallidoNoEncontrado() {
        return new NotFoundException("Esa foto ya no está en la lista (se reintentó, se descartó o se reinició el servidor).");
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
