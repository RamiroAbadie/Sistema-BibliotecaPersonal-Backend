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
import com.MiBiblioteca.biblioteca.exceptions.AnalisisFotoException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Llama a la API de Responses de OpenAI con la foto y un JSON Schema estricto
 * (Structured Outputs) y devuelve los datos leídos.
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

            Reglas:
            - Extraé SOLO datos que se lean en la imagen. No inventes ni completes con conocimiento externo.
            - Si un dato no aparece o no se lee con seguridad, devolvé null (o una lista vacía).
            - Escribí títulos y nombres con mayúsculas y minúsculas normales (no todo en mayúsculas), \
            respetando acentos y la ortografía impresa.
            - titulo: el título principal; si hay subtítulo visible, agregalo después de ", ".
            - autores: personas autoras tal como figuran (no traductores, ilustradores ni prologuistas \
            salvo que sean coautores).
            - editoriales: el sello editorial impreso (sin "Editorial" delante salvo que forme parte del nombre).
            - paginas: solo si se ve impresa la cantidad de páginas o el número de la última página; si no, null.
            - generosSugeridos: hasta 3 géneros en español que describan el libro según lo que se ve. \
            Preferí nombres de la lista de géneros existentes cuando correspondan. Lista vacía si no podés inferirlo.
            - esLibro: false si la imagen no muestra un libro.
            - observaciones: una frase corta si la foto está borrosa, cortada o hay datos dudosos; si no, null.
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

    /** Datos leídos de la foto, ya saneados. */
    public record DatosFoto(boolean esLibro, String titulo, List<String> autores, List<String> editoriales,
                            Integer paginas, List<String> generosSugeridos, String observaciones) { }

    public DatosFoto extraer(byte[] imagen, String mime, List<String> generosExistentes) {
        Map<String, Object> body = construirRequest(imagen, mime, generosExistentes);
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
        log.info("Análisis de foto con OpenAI completado en {} ms (modelo {})", ms, props.model());
        return parsearSalida(json);
    }

    // ── Request ──────────────────────────────────────────────────────────────

    Map<String, Object> construirRequest(byte[] imagen, String mime, List<String> generosExistentes) {
        String dataUrl = "data:" + mime + ";base64," + Base64.getEncoder().encodeToString(imagen);
        String pedido = "Analizá esta foto de un libro y completá los datos."
                + (generosExistentes.isEmpty() ? "" : "\nGéneros existentes: " + String.join(", ", generosExistentes) + ".");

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
                "schema", esquema())));
        body.put("store", false);
        return body;
    }

    static Map<String, Object> esquema() {
        Map<String, Object> listaTexto = Map.of("type", "array", "items", Map.of("type", "string"));
        Map<String, Object> propiedades = new LinkedHashMap<>();
        propiedades.put("esLibro", Map.of("type", "boolean"));
        propiedades.put("titulo", Map.of("type", List.of("string", "null")));
        propiedades.put("autores", listaTexto);
        propiedades.put("editoriales", listaTexto);
        propiedades.put("paginas", Map.of("type", List.of("integer", "null")));
        propiedades.put("generosSugeridos", listaTexto);
        propiedades.put("observaciones", Map.of("type", List.of("string", "null")));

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

        return new DatosFoto(
                datos.path("esLibro").asBoolean(true),
                limpiar(datos.path("titulo"), 255),
                lista(datos.path("autores"), 10),
                lista(datos.path("editoriales"), 5),
                paginas,
                lista(datos.path("generosSugeridos"), 3),
                limpiar(datos.path("observaciones"), 300));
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
            return new AnalisisFotoException(HttpStatus.SERVICE_UNAVAILABLE, "IA_LIMITE",
                    "OpenAI está limitando las solicitudes o la cuenta no tiene saldo. Probá en unos minutos o cargá el libro manualmente.");
        }
        if (s == 400 && ("invalid_image".equals(codigo) || "image_parse_error".equals(codigo))) {
            return new AnalisisFotoException(HttpStatus.UNPROCESSABLE_ENTITY, "FOTO_INVALIDA",
                    "OpenAI no pudo leer la imagen. Probá con otra foto.");
        }
        return new AnalisisFotoException(HttpStatus.BAD_GATEWAY, "IA_ERROR",
                "OpenAI no pudo procesar la foto en este momento. Probá de nuevo o cargá el libro manualmente.");
    }

    private AnalisisFotoException traducirErrorDeRed(ResourceAccessException ex) {
        Throwable causa = ex.getCause();
        if (causa instanceof HttpConnectTimeoutException || causa instanceof ConnectException
                || causa instanceof UnknownHostException) {
            log.warn("No se pudo conectar con OpenAI: {}", causa.getClass().getSimpleName());
            return new AnalisisFotoException(HttpStatus.SERVICE_UNAVAILABLE, "IA_SIN_CONEXION",
                    "El servidor no pudo conectarse con OpenAI. Revisá su conexión a internet; la carga manual sigue disponible.");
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
