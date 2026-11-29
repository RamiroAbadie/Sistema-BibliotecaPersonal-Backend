package com.MiBiblioteca.biblioteca;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.Base64;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.web.MockMultipartFile;

import com.MiBiblioteca.biblioteca.support.IntegrationTestBase;
import com.fasterxml.jackson.databind.JsonNode;

@ExtendWith(OutputCaptureExtension.class)
class AnalisisFotoIntegrationTest extends IntegrationTestBase {

    /** JPEG mínimo: alcanza con la firma para la validación por contenido. */
    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0x10, 'J', 'F', 'I', 'F', 0, 1, 2, 3, 4, 5};

    @BeforeEach
    void reiniciar() {
        OPENAI.reiniciar();
        if (jdbc.queryForObject("select count(*) from pais where nombre = 'Colombia Test'", Long.class) > 0) return;
        // Catálogo con un homónimo y una editorial con nombre parecido
        jdbc.update("insert into pais (nombre) values ('Colombia Test')");
        Long pais = jdbc.queryForObject("select max(id_pais) from pais", Long.class);
        jdbc.update("insert into autor (nombre, id_pais, sexo) values ('Gabriel García Márquez', ?, 'M')", pais);
        jdbc.update("insert into autor (nombre, id_pais, sexo) values ('Homónimo Duplicado', ?, 'M')", pais);
        jdbc.update("insert into autor (nombre, id_pais, sexo) values ('Homonimo duplicado', ?, 'M')", pais);
        jdbc.update("insert into editorial (nombre, id_pais) values ('Editorial Planetaria', ?)", pais);
        jdbc.update("insert into genero (descripcion) values ('Realismo mágico')");
    }

    @Test
    void devuelveBorradorRelacionadoConElCatalogoSinEscribirEnLaBase(CapturedOutput salida) throws Exception {
        OPENAI.responderSalida("""
                {"esLibro":true,"titulo":"Cien años de soledad","autores":["GABRIEL GARCIA MARQUEZ","Homonimo Duplicado","Autor Desconocido"],
                 "editoriales":["Planetaria"],"paginas":471,"generosSugeridos":["Realismo magico","Novela inventada"],"observaciones":null}
                """);
        Map<String, Long> antes = conteos();

        JsonNode borrador = json.readTree(mvc.perform(multipart("/api/libros/analisis-foto").file(foto(JPEG, "image/jpeg")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());

        assertThat(borrador.get("titulo").asText()).isEqualTo("Cien años de soledad");
        assertThat(borrador.get("paginas").asInt()).isEqualTo(471);
        // Coincidencia exacta (ignora mayúsculas y acentos) → preseleccionable
        assertThat(borrador.at("/autores/0/exacta").asBoolean()).isTrue();
        assertThat(borrador.at("/autores/0/candidatos/0/nombre").asText()).isEqualTo("Gabriel García Márquez");
        // Dos registros iguales → ambiguo, la persona elige
        assertThat(borrador.at("/autores/1/exacta").asBoolean()).isFalse();
        assertThat(borrador.at("/autores/1/candidatos")).hasSizeGreaterThanOrEqualTo(2);
        // Desconocido → sin candidatos (será autor nuevo)
        assertThat(borrador.at("/autores/2/candidatos")).isEmpty();
        // Parecida pero no exacta
        assertThat(borrador.at("/editoriales/0/exacta").asBoolean()).isFalse();
        assertThat(borrador.at("/editoriales/0/candidatos/0/nombre").asText()).isEqualTo("Editorial Planetaria");
        assertThat(borrador.at("/generosSugeridos/0/exacta").asBoolean()).isTrue();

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
        assertThat(req.at("/input/0/content/0/text").asText()).contains("Realismo mágico");

        // Ni la clave ni la foto aparecen en los logs
        assertThat(salida.getAll()).doesNotContain(CLAVE_FALSA).doesNotContain(Base64.getEncoder().encodeToString(JPEG));
    }

    @Test
    void datosIlegiblesQuedanVaciosConAdvertencias() throws Exception {
        OPENAI.responderSalida("""
                {"esLibro":true,"titulo":null,"autores":[],"editoriales":[],"paginas":null,"generosSugeridos":[],"observaciones":"La foto está borrosa."}
                """);
        mvc.perform(multipart("/api/libros/analisis-foto").file(foto(JPEG, "image/jpeg")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.titulo").doesNotExist())
                .andExpect(jsonPath("$.paginas").doesNotExist())
                .andExpect(jsonPath("$.autores").isEmpty())
                .andExpect(jsonPath("$.advertencias[0]").value("La foto está borrosa."));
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

        OPENAI.responderSalida("{\"esLibro\":false,\"titulo\":null,\"autores\":[],\"editoriales\":[],\"paginas\":null,\"generosSugeridos\":[],\"observaciones\":null}");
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
