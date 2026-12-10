package com.MiBiblioteca.biblioteca.service.foto;

import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.BufferingClientHttpRequestFactory;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import com.MiBiblioteca.biblioteca.config.OpenAiProperties;
import com.MiBiblioteca.biblioteca.enums.Sexo;
import com.MiBiblioteca.biblioteca.exceptions.AnalisisFotoException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Llama a la API de Responses de OpenAI con la foto y un JSON Schema estricto
 * (Structured Outputs) y devuelve los datos leídos. Con {@code openai.web-search}
 * el modelo además busca en internet lo que la foto no muestra (páginas,
 * géneros, sexo y país de autores, país de editoriales).
 *
 * Privacidad: no se loguea la foto, el cuerpo del request ni el mensaje de
 * error de OpenAI (puede incluir parte de la clave); solo status y código.
 * Se manda {@code store: false} para que OpenAI no conserve la respuesta.
 */
@Component
public class OpenAiLibroExtractor {

    private static final Logger log = LoggerFactory.getLogger(OpenAiLibroExtractor.class);

    static final String INSTRUCCIONES = """
            Sos un asistente que ayuda a catalogar los libros físicos de una biblioteca familiar \
            a partir de una foto (tapa, contratapa, lomo o página de créditos).

            Cómo trabajar:
            1. Leé en la foto el título, los autores, la editorial y, si está impresa, la cantidad de páginas \
            (también el ISBN si se ve: sirve para buscar).
            2. Si la herramienta de búsqueda web está disponible, SIEMPRE buscá el libro en internet \
            (por ISBN, o por título + autor + editorial) para completar lo que la foto no muestra: \
            cantidad de páginas, géneros, sexo y país de cada autor, y país de cada editorial. \
            Si una búsqueda no alcanza, probá con otra (por ejemplo, solo el autor o solo la editorial).
            3. Lo impreso en la foto manda: no reemplaces el título, los autores ni la editorial leídos \
            por otros encontrados en internet. Usá internet solo para completar o para corregir una palabra \
            cortada o ilegible.
            4. No inventes: si después de buscar un dato no aparece con seguridad, devolvé null (o lista vacía).

            Campos:
            - Escribí títulos y nombres con mayúsculas y minúsculas normales (no todo en mayúsculas), \
            respetando acentos y la ortografía impresa.
            - titulo: el título principal; si hay subtítulo visible, agregalo después de ", ".
            - autores: personas autoras tal como figuran (no traductores, ilustradores ni prologuistas \
            salvo que sean coautores). Para cada una:
              - sexo: "M" (masculino) o "F" (femenino), según lo que digan las fuentes (biografías, \
            pronombres con que se la nombra). Si no lo encontrás y el nombre no lo deja claro, null.
              - pais: país de nacimiento o nacionalidad, como nombre del país en español \
            ("Argentina", "Estados Unidos"), nunca el gentilicio ("argentino").
            - sinAutor: true SOLO si identificaste que la obra no tiene autor personal: anónima \
            (por ejemplo, leyendas o relatos tradicionales sin autor reconocido), institucional u oficial \
            (constituciones, leyes, códigos, documentos de un organismo) o colectiva sin autor acreditado \
            (enciclopedias, diccionarios, obras de redacción). En ese caso autores es una lista vacía: \
            no pongas "Anónimo", "Sin autor" ni el nombre de una institución o editorial como autor. \
            Si el libro tiene autor pero no se ve en la foto, buscalo; si no lo encontrás, sinAutor es false \
            y autores queda vacío: no saber quién es el autor no es lo mismo que un libro sin autor.
            - editoriales: el sello editorial impreso (sin "Editorial" delante salvo que forme parte del nombre). \
            pais: país de la sede del sello que publicó esta edición; si la foto muestra la ciudad o \
            "Impreso en ...", usalo como pista.
            - Países: si el país está en la lista de países existentes, usá exactamente ese nombre.
            - paginas: si está impresa en la foto, ese número y paginasFuente "foto". Si no, buscá la cantidad \
            de páginas de esta edición (misma editorial; si no la encontrás, la edición más común en español) \
            y paginasFuente "internet". Si no hay dato, ambos null.
            - generos: de 1 a 3 géneros elegidos SOLO de la lista de géneros permitidos, escritos exactamente \
            igual, según la foto y lo encontrado en internet. Combiná la forma (por ejemplo "Novela", \
            "Cuentos", "Ensayo") con el género o tema más específico que corresponda (por ejemplo \
            "Novela negra", "Distopía", "Historia argentina y latinoamericana"); no repitas géneros \
            casi iguales. Si el libro se pudo identificar, devolvé al menos uno.
            - esLibro: false si la imagen no muestra un libro.
            - observaciones: una frase corta si la foto está borrosa o cortada, o si hay datos dudosos \
            (por ejemplo, ediciones con distinta cantidad de páginas); si no, null.
            """;

    private final OpenAiProperties props;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;

    public OpenAiLibroExtractor(OpenAiProperties props, ObjectMapper objectMapper, RestClient.Builder builder) {
        this.props = props;
        this.objectMapper = objectMapper;
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(props.timeout());
        this.restClient = builder.clone()
                .baseUrl(props.baseUrl())
                // Bufferizado: se manda Content-Length en lugar de chunked (más compatible con proxies)
                .requestFactory(new BufferingClientHttpRequestFactory(factory))
                .build();
    }

    /** Datos leídos de la foto (y completados con internet), ya saneados. */
    /**
     * {@code sinAutor}: la IA identificó una obra sin autor personal (anónima,
     * institucional o colectiva); entonces {@code autores} viene vacía.
     */
    public record DatosFoto(boolean esLibro, String titulo, List<AutorFoto> autores, boolean sinAutor,
                            List<EditorialFoto> editoriales, Integer paginas, FuentePaginas paginasFuente,
                            List<String> generos, String observaciones) { }

    /** {@code sexo} y {@code pais} pueden venir en null si no se encontraron. */
    public record AutorFoto(String nombre, Sexo sexo, String pais) { }

    public record EditorialFoto(String nombre, String pais) { }

    public enum FuentePaginas { FOTO, INTERNET }

    public DatosFoto extraer(byte[] imagen, String mime, List<String> generosExistentes, List<String> paisesExistentes) {
        Map<String, Object> body = construirRequest(imagen, mime, generosExistentes, paisesExistentes);
        long inicio = System.nanoTime();
        Respuesta respuesta;
        try {
            respuesta = restClient.post()
                    .uri("/responses")
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("Authorization", "Bearer " + props.apiKey())
                    .body(body)
                    .exchange((req, res) -> new Respuesta(res.getStatusCode(), res.getBody().readAllBytes()));
        } catch (ResourceAccessException ex) {
            throw traducirErrorDeRed(ex);
        }
        long ms = (System.nanoTime() - inicio) / 1_000_000;

        JsonNode json = leerJson(respuesta.cuerpo());
        if (!respuesta.status().is2xxSuccessful()) {
            throw traducirErrorHttp(respuesta.status(), json);
        }
        log.info("Análisis de foto con OpenAI completado en {} ms (modelo {}, {} búsquedas web)",
                ms, props.model(), contarBusquedas(json));
        return parsearSalida(json);
    }

    // ── Request ──────────────────────────────────────────────────────────────

    Map<String, Object> construirRequest(byte[] imagen, String mime, List<String> generosExistentes,
                                         List<String> paisesExistentes) {
        String dataUrl = "data:" + mime + ";base64," + Base64.getEncoder().encodeToString(imagen);
        String pedido = (props.webSearch()
                        ? "Analizá esta foto de un libro, buscá en internet lo que falte y completá los datos."
                        : "Analizá esta foto de un libro y completá los datos. No hay búsqueda web disponible: "
                                + "completá solo lo que se vea en la foto o conozcas con seguridad.")
                + (generosExistentes.isEmpty() ? "" : "\nGéneros permitidos: " + String.join(", ", generosExistentes) + ".")
                + (paisesExistentes.isEmpty() ? "" : "\nPaíses existentes: " + String.join(", ", paisesExistentes) + ".");

        Map<String, Object> imagenItem = new LinkedHashMap<>();
        imagenItem.put("type", "input_image");
        imagenItem.put("image_url", dataUrl);
        imagenItem.put("detail", props.imageDetail());

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", props.model());
        body.put("instructions", INSTRUCCIONES);
        body.put("input", List.of(Map.of(
                "role", "user",
                "content", List.of(Map.of("type", "input_text", "text", pedido), imagenItem))));
        body.put("text", Map.of("format", Map.of(
                "type", "json_schema",
                "name", "borrador_libro",
                "strict", true,
                "schema", esquema(generosExistentes))));
        if (props.webSearch()) {
            body.put("tools", List.of(Map.of("type", "web_search")));
            body.put("tool_choice", "auto");
            body.put("max_tool_calls", props.maxBusquedas());
        }
        body.put("store", false);
        return body;
    }

    /** {@code generosPermitidos}: el modelo solo puede devolver géneros de esta lista (enum del esquema). */
    static Map<String, Object> esquema(List<String> generosPermitidos) {
        Map<String, Object> textoONull = Map.of("type", List.of("string", "null"));

        Map<String, Object> autor = new LinkedHashMap<>();
        autor.put("nombre", Map.of("type", "string"));
        autor.put("sexo", Map.of("type", List.of("string", "null"), "enum", Arrays.asList("M", "F", null)));
        autor.put("pais", textoONull);

        Map<String, Object> editorial = new LinkedHashMap<>();
        editorial.put("nombre", Map.of("type", "string"));
        editorial.put("pais", textoONull);

        Map<String, Object> propiedades = new LinkedHashMap<>();
        propiedades.put("esLibro", Map.of("type", "boolean"));
        propiedades.put("titulo", textoONull);
        propiedades.put("autores", Map.of("type", "array", "items", objeto(autor)));
        propiedades.put("sinAutor", Map.of("type", "boolean"));
        propiedades.put("editoriales", Map.of("type", "array", "items", objeto(editorial)));
        propiedades.put("paginas", Map.of("type", List.of("integer", "null")));
        propiedades.put("paginasFuente", Map.of("type", List.of("string", "null"), "enum", Arrays.asList("foto", "internet", null)));
        propiedades.put("generos", Map.of("type", "array", "items", generosPermitidos.isEmpty()
                ? Map.of("type", "string") // sin catálogo de géneros: el servicio descarta lo que venga
                : Map.of("type", "string", "enum", generosPermitidos)));
        propiedades.put("observaciones", textoONull);
        return objeto(propiedades);
    }

    /** Objeto estricto: todas las propiedades requeridas y ninguna extra (exigido por Structured Outputs). */
    private static Map<String, Object> objeto(Map<String, Object> propiedades) {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", propiedades);
        schema.put("required", new ArrayList<>(propiedades.keySet()));
        schema.put("additionalProperties", false);
        return schema;
    }

    // ── Response ─────────────────────────────────────────────────────────────

    private DatosFoto parsearSalida(JsonNode json) {
        String status = json.path("status").asText("");
        if (!status.isEmpty() && !status.equals("completed")) {
            log.warn("OpenAI devolvió status {} ({})", status, json.path("incomplete_details").path("reason").asText("-"));
            throw sinResultado();
        }
        String texto = null;
        for (JsonNode item : json.path("output")) {
            if (!"message".equals(item.path("type").asText())) continue;
            for (JsonNode contenido : item.path("content")) {
                String tipo = contenido.path("type").asText();
                if ("refusal".equals(tipo)) {
                    log.warn("OpenAI rechazó analizar la foto");
                    throw new AnalisisFotoException(HttpStatus.UNPROCESSABLE_ENTITY, "IA_SIN_RESULTADO",
                            "No se pudo analizar esta foto. Probá con otra o cargá el libro manualmente.");
                }
                if ("output_text".equals(tipo)) texto = contenido.path("text").asText();
            }
        }
        if (texto == null || texto.isBlank()) throw sinResultado();

        JsonNode datos;
        try {
            datos = objectMapper.readTree(texto);
        } catch (IOException ex) {
            log.warn("La salida de OpenAI no es JSON válido");
            throw sinResultado();
        }
        Integer paginas = datos.path("paginas").canConvertToInt() && datos.path("paginas").isNumber()
                ? datos.path("paginas").asInt() : null;
        if (paginas != null && (paginas < 1 || paginas > 20000)) paginas = null;
        FuentePaginas fuente = paginas == null ? null
                : "internet".equals(datos.path("paginasFuente").asText()) ? FuentePaginas.INTERNET : FuentePaginas.FOTO;

        List<AutorFoto> autores = new ArrayList<>();
        for (JsonNode a : datos.path("autores")) {
            String nombre = limpiar(a.path("nombre"), 255);
            if (nombre == null || autores.stream().anyMatch(x -> x.nombre().equalsIgnoreCase(nombre))) continue;
            autores.add(new AutorFoto(nombre, sexo(a.path("sexo")), limpiar(a.path("pais"), 255)));
            if (autores.size() == 10) break;
        }
        List<EditorialFoto> editoriales = new ArrayList<>();
        for (JsonNode e : datos.path("editoriales")) {
            String nombre = limpiar(e.path("nombre"), 255);
            if (nombre == null || editoriales.stream().anyMatch(x -> x.nombre().equalsIgnoreCase(nombre))) continue;
            editoriales.add(new EditorialFoto(nombre, limpiar(e.path("pais"), 255)));
            if (editoriales.size() == 5) break;
        }

        // Si devolvió autores, manda lo leído: un libro con autores no es "sin autor"
        boolean sinAutor = autores.isEmpty() && datos.path("sinAutor").asBoolean(false);

        return new DatosFoto(
                datos.path("esLibro").asBoolean(true),
                limpiar(datos.path("titulo"), 255),
                autores,
                sinAutor,
                editoriales,
                paginas,
                fuente,
                lista(datos.path("generos"), 3),
                limpiar(datos.path("observaciones"), 300));
    }

    private static Sexo sexo(JsonNode nodo) {
        String v = nodo.isTextual() ? nodo.asText().strip().toUpperCase() : "";
        return switch (v) {
            case "M" -> Sexo.M;
            case "F" -> Sexo.F;
            default -> null;
        };
    }

    private static int contarBusquedas(JsonNode json) {
        int n = 0;
        for (JsonNode item : json.path("output")) {
            if ("web_search_call".equals(item.path("type").asText())) n++;
        }
        return n;
    }

    private static String limpiar(JsonNode nodo, int max) {
        if (nodo == null || !nodo.isTextual()) return null;
        String v = nodo.asText().strip().replaceAll("\\s+", " ");
        if (v.isEmpty()) return null;
        return v.length() > max ? v.substring(0, max) : v;
    }

    private static List<String> lista(JsonNode nodo, int max) {
        List<String> out = new ArrayList<>();
        if (nodo == null || !nodo.isArray()) return out;
        for (JsonNode n : nodo) {
            String v = limpiar(n, 255);
            if (v != null && out.stream().noneMatch(v::equalsIgnoreCase)) out.add(v);
            if (out.size() == max) break;
        }
        return out;
    }

    private JsonNode leerJson(byte[] cuerpo) {
        try {
            return cuerpo.length == 0 ? objectMapper.createObjectNode() : objectMapper.readTree(cuerpo);
        } catch (IOException ex) {
            return objectMapper.createObjectNode();
        }
    }

    // ── Errores ──────────────────────────────────────────────────────────────

    private AnalisisFotoException traducirErrorHttp(HttpStatusCode status, JsonNode json) {
        String codigo = json.path("error").path("code").asText(json.path("error").path("type").asText("-"));
        // Ojo: no loguear error.message (en un 401 incluye parte de la clave)
        log.warn("OpenAI respondió {} (code={})", status.value(), codigo);
        int s = status.value();
        if (s == 401 || s == 403) {
            return new AnalisisFotoException(HttpStatus.BAD_GATEWAY, "IA_CLAVE_INVALIDA",
                    "OpenAI rechazó la clave configurada en el servidor (OPENAI_API_KEY). Mientras tanto podés cargar el libro manualmente.");
        }
        if (s == 404 || "model_not_found".equals(codigo)) {
            return new AnalisisFotoException(HttpStatus.BAD_GATEWAY, "IA_MODELO_INVALIDO",
                    "El modelo configurado en OPENAI_MODEL no existe o no está disponible para esta clave.");
        }
        if (s == 429) {
            // Sin saldo no se arregla esperando; el límite por minuto sí
            return new AnalisisFotoException(HttpStatus.SERVICE_UNAVAILABLE, "IA_LIMITE",
                    "OpenAI está limitando las solicitudes o la cuenta no tiene saldo. Probá en unos minutos o cargá el libro manualmente.",
                    !"insufficient_quota".equals(codigo));
        }
        if (s == 400 && ("invalid_image".equals(codigo) || "image_parse_error".equals(codigo))) {
            return new AnalisisFotoException(HttpStatus.UNPROCESSABLE_ENTITY, "FOTO_INVALIDA",
                    "OpenAI no pudo leer la imagen. Probá con otra foto.");
        }
        return new AnalisisFotoException(HttpStatus.BAD_GATEWAY, "IA_ERROR",
                "OpenAI no pudo procesar la foto en este momento. Probá de nuevo o cargá el libro manualmente.",
                s >= 500);
    }

    private AnalisisFotoException traducirErrorDeRed(ResourceAccessException ex) {
        Throwable causa = ex.getCause();
        if (causa instanceof HttpConnectTimeoutException || causa instanceof ConnectException
                || causa instanceof UnknownHostException) {
            log.warn("No se pudo conectar con OpenAI: {}", causa.getClass().getSimpleName());
            return new AnalisisFotoException(HttpStatus.SERVICE_UNAVAILABLE, "IA_SIN_CONEXION",
                    "El servidor no pudo conectarse con OpenAI. Revisá su conexión a internet; la carga manual sigue disponible.",
                    true);
        }
        if (causa instanceof HttpTimeoutException || causa instanceof SocketTimeoutException) {
            log.warn("OpenAI no respondió a tiempo");
            return new AnalisisFotoException(HttpStatus.GATEWAY_TIMEOUT, "IA_TIEMPO_AGOTADO",
                    "OpenAI tardó demasiado en responder. Probá de nuevo o cargá el libro manualmente.");
        }
        log.warn("Error de red con OpenAI: {}", causa != null ? causa.getClass().getSimpleName() : "-");
        return new AnalisisFotoException(HttpStatus.SERVICE_UNAVAILABLE, "IA_SIN_CONEXION",
                "No se pudo comunicar con OpenAI. Probá de nuevo o cargá el libro manualmente.");
    }

    private static AnalisisFotoException sinResultado() {
        return new AnalisisFotoException(HttpStatus.BAD_GATEWAY, "IA_SIN_RESULTADO",
                "No pudimos interpretar la respuesta del análisis. Probá con otra foto o cargá el libro manualmente.");
    }

    private record Respuesta(HttpStatusCode status, byte[] cuerpo) { }
}
