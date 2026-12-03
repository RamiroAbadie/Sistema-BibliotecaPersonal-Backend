package com.MiBiblioteca.biblioteca;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.MiBiblioteca.biblioteca.support.IntegrationTestBase;
import com.fasterxml.jackson.databind.JsonNode;

/**
 * Sello de la biblioteca y hoja de etiquetas QR, contra un MySQL real. La base
 * se comparte entre clases: se miran solo los libros creados acá.
 */
class EtiquetasIntegrationTest extends IntegrationTestBase {

    private String sfx;
    private long perfil;
    private long estante;

    @BeforeEach
    void prepararCasa() throws Exception {
        sfx = UUID.randomUUID().toString().substring(0, 6);
        perfil = crearPerfil("Ramiro " + sfx);
        JsonNode bib = leer(enviar(post("/api/bibliotecas"), Map.of("nombre", "Living " + sfx, "cantidadEstantes", 2))
                .andExpect(status().isCreated()));
        estante = bib.at("/estantes/0/idUbicacion").asLong();
    }

    @Test
    void sello_seGuardaNormalizadoYSeLeeDesdeCualquierDispositivo() throws Exception {
        Map<String, Object> sello = new HashMap<>();
        sello.put("nombre", "  Biblioteca   de los Abadie ");
        sello.put("lema", "Ex libris");
        sello.put("logo", "iniciales");
        sello.put("iniciales", "ra");
        sello.put("tinta", "bordo");
        sello.put("direccion", "192.168.0.20:8080/");

        JsonNode guardado = leer(enviar(put("/api/sello"), sello).andExpect(status().isOk()));
        assertThat(guardado.get("nombre").asText()).isEqualTo("Biblioteca de los Abadie");
        assertThat(guardado.get("iniciales").asText()).isEqualTo("RA");
        assertThat(guardado.get("direccion").asText()).isEqualTo("http://192.168.0.20:8080");

        JsonNode leido = leer(mvc.perform(get("/api/sello")).andExpect(status().isOk()));
        assertThat(leido).isEqualTo(guardado);

        // Sin dirección: el QR usa la del navegador
        sello.put("direccion", "");
        assertThat(leer(enviar(put("/api/sello"), sello).andExpect(status().isOk())).get("direccion").isNull()).isTrue();
    }

    @Test
    void sello_rechazaUnaDireccionConRutaOUnLogoRaro() throws Exception {
        Map<String, Object> sello = new HashMap<>(Map.of("nombre", "Casa", "logo", "buho", "tinta", "tinta",
                "direccion", "http://192.168.0.20:8080/libros/3"));
        JsonNode error = leer(enviar(put("/api/sello"), sello).andExpect(status().isBadRequest()));
        assertThat(error.at("/fieldErrors/direccion").asText()).contains("http://192.168.0.20:8080");

        sello.put("direccion", "ftp://casa");
        enviar(put("/api/sello"), sello).andExpect(status().isBadRequest());

        sello.put("direccion", null);
        sello.put("logo", "<script>");
        JsonNode logo = leer(enviar(put("/api/sello"), sello).andExpect(status().isBadRequest()));
        assertThat(logo.at("/fieldErrors/logo").isMissingNode()).isFalse();
    }

    @Test
    void hoja_seJuntaEnOrdenSinDuplicadosYSeMarcaImpresa() throws Exception {
        long a = crearLibro("Rayuela " + sfx);
        long b = crearLibro("Ficciones " + sfx);
        long c = crearLibro("Bestiario " + sfx);

        enviar(post("/api/etiquetas/hoja"), Map.of("ids", List.of(b, a))).andExpect(status().isOk());
        // Volver a agregar uno que ya está no lo mueve de lugar
        JsonNode hoja = leer(enviar(post("/api/etiquetas/hoja"), Map.of("ids", List.of(a, c))).andExpect(status().isOk()));
        assertThat(enHoja(hoja)).containsExactly(b, a, c);

        // Quitar uno que nunca se imprimió lo borra del todo
        hoja = leer(mvc.perform(delete("/api/etiquetas/hoja/" + a)).andExpect(status().isOk()));
        assertThat(enHoja(hoja)).containsExactly(b, c);
        assertThat(buscar(hoja, a)).isNull();

        // Impresas: salen de la hoja y quedan con fecha
        hoja = leer(enviar(post("/api/etiquetas/impresas"), Map.of("ids", List.of(b, c))).andExpect(status().isOk()));
        assertThat(enHoja(hoja)).isEmpty();
        assertThat(buscar(hoja, b).get("impresa").isNull()).isFalse();

        // Se puede volver a poner en la hoja (una etiqueta que se arruinó) sin perder la fecha anterior
        hoja = leer(enviar(post("/api/etiquetas/hoja"), Map.of("ids", List.of(b))).andExpect(status().isOk()));
        assertThat(enHoja(hoja)).containsExactly(b);
        assertThat(buscar(hoja, b).get("impresa").isNull()).isFalse();

        // Y quitarla de la hoja conserva que ya tuvo etiqueta
        hoja = leer(mvc.perform(delete("/api/etiquetas/hoja/" + b)).andExpect(status().isOk()));
        assertThat(buscar(hoja, b).get("enHoja").asBoolean()).isFalse();
        assertThat(buscar(hoja, b).get("impresa").isNull()).isFalse();
    }

    @Test
    void hoja_libroInexistenteEs404YBorrarUnLibroBorraSuEtiqueta() throws Exception {
        long a = crearLibro("Cuentos " + sfx);
        enviar(post("/api/etiquetas/hoja"), Map.of("ids", List.of(a, 999_999_999L))).andExpect(status().isNotFound());
        assertThat(buscar(leer(mvc.perform(get("/api/etiquetas"))), a)).isNull();

        enviar(post("/api/etiquetas/hoja"), Map.of("ids", List.of(a))).andExpect(status().isOk());
        mvc.perform(delete("/api/libros/" + a).header(PERFIL, perfil)).andExpect(status().isNoContent());
        assertThat(buscar(leer(mvc.perform(get("/api/etiquetas"))), a)).isNull();

        enviar(post("/api/etiquetas/hoja"), Map.of("ids", List.of())).andExpect(status().isBadRequest());
    }

    // ── Apoyo ────────────────────────────────────────────────────────────────

    private ResultActions enviar(MockHttpServletRequestBuilder req, Object body) throws Exception {
        return mvc.perform(req.header(PERFIL, perfil).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)));
    }

    private long crearLibro(String titulo) throws Exception {
        Map<String, Object> m = new HashMap<>();
        m.put("titulo", titulo);
        m.put("paginas", 200);
        m.put("ubicacionId", estante);
        m.put("autores", List.of(Map.of("nombre", "Julio Cortázar", "sexo", "M", "paisNombre", "Argentina")));
        m.put("generos", List.of(Map.of("descripcion", "Novela")));
        m.put("editoriales", List.of(Map.of("nombre", "Sudamericana", "paisNombre", "Argentina")));
        return leer(enviar(post("/api/libros"), m).andExpect(status().isCreated())).get("idLibro").asLong();
    }

    private List<Long> enHoja(JsonNode hoja) {
        List<Long> ids = new ArrayList<>();
        hoja.forEach(e -> { if (e.get("enHoja").asBoolean()) ids.add(e.get("idLibro").asLong()); });
        return ids;
    }

    private static JsonNode buscar(JsonNode hoja, long id) {
        for (JsonNode e : hoja) if (e.get("idLibro").asLong() == id) return e;
        return null;
    }

    private JsonNode leer(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString());
    }
}
