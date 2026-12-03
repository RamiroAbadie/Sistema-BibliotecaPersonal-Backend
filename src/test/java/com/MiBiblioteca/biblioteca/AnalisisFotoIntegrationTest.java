package com.MiBiblioteca.biblioteca;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.web.MockMultipartFile;

import com.MiBiblioteca.biblioteca.entity.dto.BorradorLibroResponse;
import com.MiBiblioteca.biblioteca.service.foto.AnalisisFotoService;
import com.MiBiblioteca.biblioteca.support.IntegrationTestBase;
import com.fasterxml.jackson.databind.JsonNode;

@ExtendWith(OutputCaptureExtension.class)
class AnalisisFotoIntegrationTest extends IntegrationTestBase {

    /** JPEG mínimo: alcanza con la firma para la validación por contenido. */
    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0x10, 'J', 'F', 'I', 'F', 0, 1, 2, 3, 4, 5};

    @Autowired AnalisisFotoService analisisFotoService;

    @BeforeEach
    void reiniciar() {
        OPENAI.reiniciar();
        // Todos los tests mandan la misma foto: sin esto se reutilizaría el análisis anterior
        jdbc.update("delete from analisis_foto");
        if (jdbc.queryForObject("select count(*) from pais where nombre = 'Colombia Test'", Long.class) > 0) return;
        // Catálogo con un homónimo y una editorial con nombre parecido
        jdbc.update("insert into pais (nombre) values ('Colombia Test')");
        Long pais = jdbc.queryForObject("select max(id_pais) from pais", Long.class);
        jdbc.update("insert into autor (nombre, id_pais, sexo) values ('Gabriel García Márquez', ?, 'M')", pais);
        jdbc.update("insert into autor (nombre, id_pais, sexo) values ('Homónimo Duplicado', ?, 'M')", pais);
        jdbc.update("insert into autor (nombre, id_pais, sexo) values ('Homonimo duplicado', ?, 'M')", pais);
        jdbc.update("insert into editorial (nombre, id_pais) values ('Editorial Planetaria', ?)", pais);
        // "Realismo mágico" ya viene en la lista base (V3)
    }

    @Test
    void devuelveBorradorRelacionadoConElCatalogoSinEscribirEnLaBase(CapturedOutput salida) throws Exception {
        OPENAI.responderSalida("""
                {"esLibro":true,"titulo":"Cien años de soledad",
                 "autores":[{"nombre":"GABRIEL GARCIA MARQUEZ","sexo":"M","pais":"Colombia"},
                            {"nombre":"Homonimo Duplicado","sexo":null,"pais":null},
                            {"nombre":"Autora Desconocida","sexo":"F","pais":"colombia test"}],
                 "editoriales":[{"nombre":"Planetaria","pais":"País Inventado"}],"paginas":471,"paginasFuente":"internet",
                 "generos":["Realismo magico","Novela inventada"],"observaciones":null}
                """);
        Map<String, Long> antes = conteos();

        JsonNode borrador = json.readTree(mvc.perform(multipart("/api/libros/analisis-foto").file(foto(JPEG, "image/jpeg")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());

        assertThat(borrador.get("titulo").asText()).isEqualTo("Cien años de soledad");
        assertThat(borrador.get("paginas").asInt()).isEqualTo(471);
        assertThat(borrador.get("paginasFuente").asText()).isEqualTo("INTERNET");
        assertThat(borrador.get("advertencias").toString()).contains("se buscó en internet");
        // Coincidencia exacta (ignora mayúsculas y acentos) → preseleccionable
        assertThat(borrador.at("/autores/0/exacta").asBoolean()).isTrue();
        assertThat(borrador.at("/autores/0/candidatos/0/nombre").asText()).isEqualTo("Gabriel García Márquez");
        // Dos registros iguales → ambiguo, la persona elige
        assertThat(borrador.at("/autores/1/exacta").asBoolean()).isFalse();
        assertThat(borrador.at("/autores/1/candidatos")).hasSizeGreaterThanOrEqualTo(2);
        // Desconocido → sin candidatos (será autor nuevo)
        assertThat(borrador.at("/autores/2/candidatos")).isEmpty();
        // Datos buscados para precargar el alta: el país usa el nombre del catálogo si coincide
        assertThat(borrador.at("/autores/2/sexo").asText()).isEqualTo("F");
        assertThat(borrador.at("/autores/2/pais").asText()).isEqualTo("Colombia Test");
        assertThat(borrador.at("/autores/1/sexo").isMissingNode() || borrador.at("/autores/1/sexo").isNull()).isTrue();
        assertThat(borrador.at("/editoriales/0/pais").asText()).isEqualTo("País Inventado");
        // Parecida pero no exacta
        assertThat(borrador.at("/editoriales/0/exacta").asBoolean()).isFalse();
        assertThat(borrador.at("/editoriales/0/candidatos/0/nombre").asText()).isEqualTo("Editorial Planetaria");
        // Géneros: solo de la lista fija; "Novela inventada" se descarta
        assertThat(borrador.get("generosSugeridos")).hasSize(1);
        assertThat(borrador.at("/generosSugeridos/0/exacta").asBoolean()).isTrue();
        assertThat(borrador.at("/generosSugeridos/0/candidatos/0/nombre").asText()).isEqualTo("Realismo mágico");

        // Analizar no crea ni modifica nada
        assertThat(conteos()).isEqualTo(antes);

        // Request real a OpenAI: Responses API + Structured Outputs + imagen en data URL
        assertThat(OPENAI.ultimoAuth()).isEqualTo("Bearer " + CLAVE_FALSA);
        // Cuerpo con Content-Length (no chunked): compatible con cualquier proxy/servidor
        assertThat(OPENAI.ultimoContentLength()).isEqualTo(String.valueOf(OPENAI.ultimoBody().getBytes(java.nio.charset.StandardCharsets.UTF_8).length));
        JsonNode req = json.readTree(OPENAI.ultimoBody());
        assertThat(req.get("model").asText()).isEqualTo("modelo-de-prueba");
        assertThat(req.get("store").asBoolean()).isFalse();
        assertThat(req.at("/text/format/type").asText()).isEqualTo("json_schema");
        assertThat(req.at("/text/format/strict").asBoolean()).isTrue();
        assertThat(req.at("/text/format/schema/additionalProperties").asBoolean()).isFalse();
        JsonNode imagen = req.at("/input/0/content/1");
        assertThat(imagen.get("type").asText()).isEqualTo("input_image");
        assertThat(imagen.get("image_url").asText()).isEqualTo("data:image/jpeg;base64," + Base64.getEncoder().encodeToString(JPEG));
        assertThat(req.at("/input/0/content/0/text").asText()).contains("Realismo mágico").contains("Colombia Test");
        // Búsqueda web habilitada y acotada
        assertThat(req.at("/tools/0/type").asText()).isEqualTo("web_search");
        assertThat(req.get("max_tool_calls").asInt()).isPositive();
        assertThat(req.at("/text/format/schema/properties/autores/items/additionalProperties").asBoolean()).isFalse();
        assertThat(req.at("/text/format/schema/properties/generos/items/enum").toString())
                .contains("Realismo mágico").contains("Thriller y suspenso"); // lista base (V3)

        // Ni la clave ni la foto aparecen en los logs
        assertThat(salida.getAll()).doesNotContain(CLAVE_FALSA).doesNotContain(Base64.getEncoder().encodeToString(JPEG));
    }

    @Test
    void datosIlegiblesQuedanVaciosConAdvertencias() throws Exception {
        OPENAI.responderSalida("""
                {"esLibro":true,"titulo":null,"autores":[],"editoriales":[],"paginas":null,"paginasFuente":null,"generos":[],"observaciones":"La foto está borrosa."}
                """);
        mvc.perform(multipart("/api/libros/analisis-foto").file(foto(JPEG, "image/jpeg")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.titulo").doesNotExist())
                .andExpect(jsonPath("$.paginas").doesNotExist())
                .andExpect(jsonPath("$.paginasFuente").doesNotExist())
                .andExpect(jsonPath("$.autores").isEmpty())
                // No encontrar autores no es lo mismo que un libro sin autor
                .andExpect(jsonPath("$.sinAutor").value(false))
                .andExpect(jsonPath("$.advertencias").value(org.hamcrest.Matchers.hasItem("No se encontraron autores en la foto.")))
                .andExpect(jsonPath("$.advertencias[0]").value("La foto está borrosa."));
    }

    @Test
    void libroSinAutorReconocidoPorLaIa() throws Exception {
        OPENAI.responderSalida("""
                {"esLibro":true,"titulo":"Constitución de la Nación Argentina","autores":[],"sinAutor":true,
                 "editoriales":[],"paginas":120,"paginasFuente":"foto","generos":[],"observaciones":null}
                """);
        mvc.perform(multipart("/api/libros/analisis-foto").file(foto(JPEG, "image/jpeg")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sinAutor").value(true))
                .andExpect(jsonPath("$.autores").isEmpty())
                .andExpect(jsonPath("$.advertencias").value(org.hamcrest.Matchers.hasItem(
                        org.hamcrest.Matchers.startsWith("Se identificó como un libro sin autor"))))
                .andExpect(jsonPath("$.advertencias").value(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.hasItem("No se encontraron autores en la foto."))));

        JsonNode esquema = json.readTree(OPENAI.ultimoBody()).at("/text/format/schema");
        assertThat(esquema.at("/properties/sinAutor/type").asText()).isEqualTo("boolean");
        assertThat(esquema.get("required").toString()).contains("\"sinAutor\"");
    }

    @Test
    void siLaIaDevuelveAutoresNoEsSinAutor() throws Exception {
        OPENAI.responderSalida("""
                {"esLibro":true,"titulo":"Robin Hood","autores":[{"nombre":"Howard Pyle","sexo":"M","pais":"Estados Unidos"}],
                 "sinAutor":true,"editoriales":[],"paginas":null,"paginasFuente":null,"generos":[],"observaciones":null}
                """);
        mvc.perform(multipart("/api/libros/analisis-foto").file(foto(JPEG, "image/jpeg")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sinAutor").value(false))
                .andExpect(jsonPath("$.autores[0].nombreDetectado").value("Howard Pyle"));
    }

    @Test
    void validaFormatoYTamanioSinLlamarAOpenAi() throws Exception {
        mvc.perform(multipart("/api/libros/analisis-foto").file(foto("no soy una imagen".getBytes(), "image/jpeg")))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("FOTO_FORMATO_INVALIDO"));

        byte[] heic = {0, 0, 0, 0x18, 'f', 't', 'y', 'p', 'h', 'e', 'i', 'c', 0, 0};
        mvc.perform(multipart("/api/libros/analisis-foto").file(foto(heic, "image/heic")))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("HEIC")));

        byte[] grande = new byte[1024 * 1024 + 10];
        System.arraycopy(JPEG, 0, grande, 0, JPEG.length);
        mvc.perform(multipart("/api/libros/analisis-foto").file(foto(grande, "image/jpeg")))
                .andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.code").value("FOTO_DEMASIADO_GRANDE"));

        mvc.perform(multipart("/api/libros/analisis-foto"))
                .andExpect(status().isBadRequest());

        assertThat(OPENAI.llamadas()).isZero();
    }

    @Test
    void erroresDeOpenAiSonRecuperablesYNoFiltranLaClave(CapturedOutput salida) throws Exception {
        OPENAI.responder(401, """
                {"error":{"message":"Incorrect API key provided: %s","type":"invalid_request_error","code":"invalid_api_key"}}
                """.formatted(CLAVE_FALSA));
        mvc.perform(multipart("/api/libros/analisis-foto").file(foto(JPEG, "image/jpeg")))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.code").value("IA_CLAVE_INVALIDA"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("sk-"))));

        OPENAI.responder(429, "{\"error\":{\"code\":\"rate_limit_exceeded\"}}");
        mvc.perform(multipart("/api/libros/analisis-foto").file(foto(JPEG, "image/jpeg")))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("IA_LIMITE"));

        OPENAI.responder(500, "<html>error</html>");
        mvc.perform(multipart("/api/libros/analisis-foto").file(foto(JPEG, "image/jpeg")))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.code").value("IA_ERROR"));

        OPENAI.responder(200, """
                {"status":"completed","output":[{"type":"message","content":[{"type":"refusal","refusal":"No."}]}]}
                """);
        mvc.perform(multipart("/api/libros/analisis-foto").file(foto(JPEG, "image/jpeg")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("IA_SIN_RESULTADO"));

        OPENAI.responder(200, "{\"status\":\"incomplete\",\"incomplete_details\":{\"reason\":\"max_output_tokens\"},\"output\":[]}");
        mvc.perform(multipart("/api/libros/analisis-foto").file(foto(JPEG, "image/jpeg")))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.code").value("IA_SIN_RESULTADO"));

        OPENAI.responderSalida("{\"esLibro\":false,\"titulo\":null,\"autores\":[],\"editoriales\":[],\"paginas\":null,\"paginasFuente\":null,\"generos\":[],\"observaciones\":null}");
        mvc.perform(multipart("/api/libros/analisis-foto").file(foto(JPEG, "image/jpeg")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("FOTO_SIN_LIBRO"));

        OPENAI.responderSalida("{}");
        OPENAI.demorar(3000); // timeout de prueba: 2s
        mvc.perform(multipart("/api/libros/analisis-foto").file(foto(JPEG, "image/jpeg")))
                .andExpect(status().isGatewayTimeout())
                .andExpect(jsonPath("$.code").value("IA_TIEMPO_AGOTADO"));

        assertThat(salida.getAll()).doesNotContain(CLAVE_FALSA);
    }

    // ── Historial: no pagar dos veces el mismo análisis ──────────────────────

    private static final String SALIDA_RAYUELA = """
            {"esLibro":true,"titulo":"Rayuela","autores":[{"nombre":"Autor Nuevo Del Historial","sexo":"M","pais":"Argentina"}],
             "sinAutor":false,"editoriales":[],"paginas":600,"paginasFuente":"foto","generos":["Novela"],"observaciones":null}
            """;

    @Test
    void laMismaFotoSeReutilizaSinLlamarDeNuevoAOpenAi() throws Exception {
        OPENAI.responderSalida(SALIDA_RAYUELA);
        JsonNode primero = analizar(JPEG, "");
        assertThat(primero.get("reutilizado").asBoolean()).isFalse();
        assertThat(primero.get("analisisId").isNumber()).isTrue();
        assertThat(OPENAI.llamadas()).isEqualTo(1);

        // Aunque OpenAI ahora fallaría, la misma foto no se vuelve a mandar
        OPENAI.responder(500, "{}");
        JsonNode segundo = analizar(JPEG, "");
        assertThat(segundo.get("reutilizado").asBoolean()).isTrue();
        assertThat(segundo.get("analisisId").asLong()).isEqualTo(primero.get("analisisId").asLong());
        assertThat(segundo.get("titulo").asText()).isEqualTo("Rayuela");
        assertThat(OPENAI.llamadas()).isEqualTo(1);

        // forzar=true: se analiza de nuevo y reemplaza lo guardado (sigue siendo una sola entrada)
        OPENAI.responderSalida(SALIDA_RAYUELA.replace("Rayuela", "Rayuela (2da)"));
        JsonNode forzado = analizar(JPEG, "?forzar=true");
        assertThat(forzado.get("reutilizado").asBoolean()).isFalse();
        assertThat(forzado.get("titulo").asText()).isEqualTo("Rayuela (2da)");
        assertThat(OPENAI.llamadas()).isEqualTo(2);
        assertThat(contar("analisis_foto")).isEqualTo(1);
    }

    @Test
    void seListaSeRetomaSeVeLaFotoYSeBorra() throws Exception {
        OPENAI.responderSalida(SALIDA_RAYUELA);
        long id = analizar(JPEG, "").get("analisisId").asLong();

        mvc.perform(get("/api/libros/analisis-foto"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.analisis[0].id").value(id))
                .andExpect(jsonPath("$.analisis[0].titulo").value("Rayuela"))
                .andExpect(jsonPath("$.analisis[0].autores[0]").value("Autor Nuevo Del Historial"))
                .andExpect(jsonPath("$.analisis[0].fecha").isNotEmpty())
                .andExpect(jsonPath("$.analisis[0].foto").doesNotExist())
                .andExpect(jsonPath("$.enCurso").value(0));

        mvc.perform(get("/api/libros/analisis-foto/" + id + "/foto"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/jpeg"))
                .andExpect(content().bytes(JPEG));

        // Retomar recalcula contra el catálogo actual: el autor se cargó después del análisis
        mvc.perform(get("/api/libros/analisis-foto/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.autores[0].candidatos").isEmpty());
        Long pais = jdbc.queryForObject("select max(id_pais) from pais", Long.class);
        jdbc.update("insert into autor (nombre, id_pais, sexo) values ('Autor Nuevo Del Historial', ?, 'M')", pais);
        try {
            mvc.perform(get("/api/libros/analisis-foto/" + id))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.reutilizado").value(true))
                    .andExpect(jsonPath("$.analisisId").value(id))
                    .andExpect(jsonPath("$.autores[0].exacta").value(true));
        } finally {
            jdbc.update("delete from autor where nombre = 'Autor Nuevo Del Historial'");
        }
        assertThat(OPENAI.llamadas()).isEqualTo(1);

        mvc.perform(delete("/api/libros/analisis-foto/" + id)).andExpect(status().isNoContent());
        mvc.perform(get("/api/libros/analisis-foto/" + id))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NO_ENCONTRADO"));
        mvc.perform(get("/api/libros/analisis-foto/" + id + "/foto")).andExpect(status().isNotFound());
        mvc.perform(delete("/api/libros/analisis-foto/" + id)).andExpect(status().isNotFound());
    }

    @Test
    void seConservanSoloLosMasRecientes() throws Exception {
        OPENAI.responderSalida(SALIDA_RAYUELA);
        long primero = 0;
        for (int i = 0; i < 12; i++) {
            long id = analizar(jpegDistinto(i), "").get("analisisId").asLong();
            if (i == 0) primero = id;
        }
        assertThat(contar("analisis_foto")).isEqualTo(10);
        mvc.perform(get("/api/libros/analisis-foto/" + primero)).andExpect(status().isNotFound());
        mvc.perform(get("/api/libros/analisis-foto")).andExpect(jsonPath("$.analisis.length()").value(10));
    }

    @Test
    void unaFotoSinLibroNoSeGuarda() throws Exception {
        OPENAI.responderSalida("{\"esLibro\":false,\"titulo\":null,\"autores\":[],\"editoriales\":[],\"paginas\":null,\"paginasFuente\":null,\"generos\":[],\"observaciones\":null}");
        mvc.perform(multipart("/api/libros/analisis-foto").file(foto(JPEG, "image/jpeg")))
                .andExpect(status().isUnprocessableEntity());
        assertThat(contar("analisis_foto")).isZero();
    }

    @Test
    void siLaMismaFotoSeEstaAnalizandoSeEsperaEseResultado() throws Exception {
        // Caso típico: se cancela en el navegador (el servidor sigue esperando a OpenAI) y se reintenta
        OPENAI.responderSalida(SALIDA_RAYUELA);
        OPENAI.demorar(800);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<BorradorLibroResponse> a = pool.submit(() -> analisisFotoService.analizar(foto(JPEG, "image/jpeg"), false));
            Thread.sleep(200);
            Future<BorradorLibroResponse> b = pool.submit(() -> analisisFotoService.analizar(foto(JPEG, "image/jpeg"), false));
            // Mientras tanto, el historial avisa que hay uno en curso (para que la lista se actualice sola)
            mvc.perform(get("/api/libros/analisis-foto"))
                    .andExpect(jsonPath("$.enCurso").value(1))
                    .andExpect(jsonPath("$.analisis").isEmpty());
            assertThat(a.get(5, TimeUnit.SECONDS).titulo()).isEqualTo("Rayuela");
            assertThat(b.get(5, TimeUnit.SECONDS).titulo()).isEqualTo("Rayuela");
        } finally {
            pool.shutdownNow();
        }
        assertThat(OPENAI.llamadas()).isEqualTo(1);
        mvc.perform(get("/api/libros/analisis-foto"))
                .andExpect(jsonPath("$.enCurso").value(0))
                .andExpect(jsonPath("$.analisis[0].titulo").value("Rayuela"));
    }

    private JsonNode analizar(byte[] datos, String query) throws Exception {
        return json.readTree(mvc.perform(multipart("/api/libros/analisis-foto" + query).file(foto(datos, "image/jpeg")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
    }

    private static byte[] jpegDistinto(int n) {
        byte[] b = java.util.Arrays.copyOf(JPEG, JPEG.length + 1);
        b[b.length - 1] = (byte) n;
        return b;
    }

    @Test
    void configExponeDisponibilidadSinSecretos() throws Exception {
        String cuerpo = mvc.perform(get("/api/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.analisisFotoDisponible").value(true))
                .andReturn().getResponse().getContentAsString();
        assertThat(cuerpo).doesNotContain(CLAVE_FALSA).doesNotContain("modelo-de-prueba");
    }

    private static MockMultipartFile foto(byte[] datos, String tipo) {
        return new MockMultipartFile("foto", "foto.jpg", tipo, datos);
    }

    private Map<String, Long> conteos() {
        return Map.of("libro", contar("libro"), "autor", contar("autor"), "editorial", contar("editorial"),
                "genero", contar("genero"), "pais", contar("pais"), "ubicacion", contar("ubicacion"));
    }
}
