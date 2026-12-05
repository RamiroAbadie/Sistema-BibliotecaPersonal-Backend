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
 * El orden real de los libros dentro de un estante: opcional (los que no se
 * ubican quedan sin lugar, al final y por título), se conserva mientras el
 * libro está afuera y se pierde al pasar a otro estante.
 */
class OrdenEstanteIntegrationTest extends IntegrationTestBase {

    private String sfx;
    private long ramiro;
    private long estante1, estante2;

    @BeforeEach
    void prepararCasa() throws Exception {
        sfx = UUID.randomUUID().toString().substring(0, 6);
        ramiro = crearPerfil("Ramiro " + sfx);
        JsonNode bib = leer(como(ramiro, post("/api/bibliotecas"), Map.of("nombre", "Living " + sfx, "cantidadEstantes", 2))
                .andExpect(status().isCreated()));
        estante1 = bib.at("/estantes/0/idUbicacion").asLong();
        estante2 = bib.at("/estantes/1/idUbicacion").asLong();
    }

    @Test
    void ordenarParteDelEstante_losDemasQuedanSinLugarAlFinalPorTitulo() throws Exception {
        long ficciones = crearLibro("Ficciones " + sfx, estante1);
        long aleph = crearLibro("El Aleph " + sfx, estante1);
        long rayuela = crearLibro("Rayuela " + sfx, estante1);
        long bestiario = crearLibro("Bestiario " + sfx, estante1);
        long enOtro = crearLibro("Otro estante " + sfx, estante2);
        assertThat(leer(mvc.perform(get("/api/libros/" + rayuela))).get("posicion").isNull()).isTrue();
        long version = leer(mvc.perform(get("/api/libros/" + rayuela))).get("version").asLong();

        JsonNode estante = leer(ordenar(estante1, rayuela, ficciones).andExpect(status().isOk()));
        assertThat(titulos(estante)).containsExactly(
                "Rayuela " + sfx, "Ficciones " + sfx, "Bestiario " + sfx, "El Aleph " + sfx);
        assertThat(posiciones(estante)).containsExactly("1", "2", "null", "null");

        // Lo ve todo el catálogo; no es un movimiento: ni versión nueva ni evento
        JsonNode r = leer(mvc.perform(get("/api/libros/" + rayuela)));
        assertThat(r.get("posicion").asInt()).isEqualTo(1);
        assertThat(r.get("version").asLong()).isEqualTo(version);
        assertThat(contar("evento_libro where id_libro in (" + rayuela + "," + ficciones + ")")).isEqualTo(2); // los dos AGREGADO
        assertThat(leer(mvc.perform(get("/api/libros/" + enOtro))).get("posicion").isNull()).isTrue();

        // Volver a ordenar renumera desde 1 y deja sin lugar a los que no se nombran
        estante = leer(ordenar(estante1, bestiario, aleph, rayuela).andExpect(status().isOk()));
        assertThat(titulos(estante)).containsExactly(
                "Bestiario " + sfx, "El Aleph " + sfx, "Rayuela " + sfx, "Ficciones " + sfx);
        assertThat(posiciones(estante)).containsExactly("1", "2", "3", "null");

        // Lista vacía: el estante vuelve a no tener orden
        estante = leer(ordenar(estante1).andExpect(status().isOk()));
        assertThat(posiciones(estante)).containsOnly("null");
        assertThat(titulos(estante)).containsExactly(
                "Bestiario " + sfx, "El Aleph " + sfx, "Ficciones " + sfx, "Rayuela " + sfx);
    }

    @Test
    void afueraConservaSuLugar_yAlCambiarDeEstanteQuedaSinLugar() throws Exception {
        long a = crearLibro("A " + sfx, estante1);
        long b = crearLibro("B " + sfx, estante1);
        long c = crearLibro("C " + sfx, estante1);
        long d = crearLibro("D " + sfx, estante1);
        ordenar(estante1, d, c, b, a).andExpect(status().isOk());

        // Afuera sigue en el orden (se ve su hueco) y vuelve a su lugar
        como(ramiro, post("/api/libros/" + c + "/salida"), Map.of("modo", "LEYENDO")).andExpect(status().isOk());
        assertThat(posicion(c)).isEqualTo("2");
        ordenar(estante1, c, d, b, a).andExpect(status().isOk()); // un libro afuera también se puede ordenar
        como(ramiro, post("/api/libros/" + c + "/devolucion"), Map.of()).andExpect(status().isOk());
        assertThat(posicion(c)).isEqualTo("1");

        // Devuelto a otro estante, mudado o editado con otro estante: sin lugar en el nuevo
        como(ramiro, post("/api/libros/" + d + "/salida"), Map.of("modo", "FUERA")).andExpect(status().isOk());
        como(ramiro, post("/api/libros/" + d + "/devolucion"), Map.of("ubicacionId", estante2)).andExpect(status().isOk());
        assertThat(posicion(d)).isEqualTo("null");
        como(ramiro, patch("/api/libros/" + b + "/ubicacion"), Map.of("ubicacionId", estante2)).andExpect(status().isOk());
        assertThat(posicion(b)).isEqualTo("null");

        // Editar sin cambiar el estante no lo saca de su lugar; cambiándolo, sí
        como(ramiro, put("/api/libros/" + a), libro("A editado " + sfx, estante1)).andExpect(status().isOk());
        assertThat(posicion(a)).isEqualTo("4");
        como(ramiro, put("/api/libros/" + a), libro("A editado " + sfx, estante2)).andExpect(status().isOk());
        assertThat(posicion(a)).isEqualTo("null");

        // Volver al estante viejo (mudándolo) tampoco le devuelve el lugar: hay que ubicarlo de nuevo
        como(ramiro, patch("/api/libros/" + b + "/ubicacion"), Map.of("ubicacionId", estante1)).andExpect(status().isOk());
        assertThat(posicion(b)).isEqualTo("null");
        assertThat(titulos(leer(ordenar(estante1, c).andExpect(status().isOk())))).containsExactly("C " + sfx, "B " + sfx);
    }

    @Test
    void ordenConDatosViejosOInvalidos() throws Exception {
        long a = crearLibro("A " + sfx, estante1);
        long b = crearLibro("B " + sfx, estante1);
        long ajeno = crearLibro("Ajeno " + sfx, estante2);

        // Un libro repetido: error de validación
        ordenar(estante1, a, b, a).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.libros").value("Un libro aparece dos veces en el orden"));
        enviar(put("/api/bibliotecas/estantes/" + estante1 + "/orden"), Map.of()).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.libros").exists());

        // Mientras se ordenaba, uno pasó a otro estante o se borró: 409 y no se guarda nada
        ordenar(estante1, a, ajeno, b).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Mientras ordenabas, «Ajeno " + sfx + "» pasó a Living " + sfx
                        + " · Estante 2. Revisá el orden y volvé a guardar."));
        como(ramiro, delete("/api/libros/" + ajeno)).andExpect(status().isNoContent());
        ordenar(estante1, b, ajeno).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Mientras ordenabas, se borró uno de los libros. Revisá el orden y volvé a guardar."));
        assertThat(posicion(a)).isEqualTo("null");
        assertThat(posicion(b)).isEqualTo("null");

        // Un estante que no existe
        ordenar(999_999_999L, a).andExpect(status().isNotFound());
    }

    @Test
    void espaciosEntreTandas_seGuardanYNoSePierdenCuandoSeVaElPrimeroDeLaTanda() throws Exception {
        long a = crearLibro("A " + sfx, estante1);
        long b = crearLibro("B " + sfx, estante1);
        long c = crearLibro("C " + sfx, estante1);
        long d = crearLibro("D " + sfx, estante1);
        long e = crearLibro("E " + sfx, estante1);
        long version = leer(mvc.perform(get("/api/libros/" + c))).get("version").asLong();

        // Tandas: [A B] · [C D] · [E]. Un espacio antes del primero no cuenta.
        JsonNode estante = leer(ordenarConEspacios(estante1, List.of(a, b, c, d, e), List.of(a, c, e)).andExpect(status().isOk()));
        assertThat(espacios(estante)).containsExactly("false", "false", "true", "false", "true");
        assertThat(leer(mvc.perform(get("/api/libros/" + c))).get("version").asLong()).isEqualTo(version);

        // Se va C (empezaba la tanda): el espacio pasa a D
        como(ramiro, patch("/api/libros/" + c + "/ubicacion"), Map.of("ubicacionId", estante2)).andExpect(status().isOk());
        assertThat(espacioAntes(c)).isFalse();
        assertThat(espacioAntes(d)).isTrue();
        // Afuera conserva su espacio; devuelto a su estante, también
        como(ramiro, post("/api/libros/" + d + "/salida"), Map.of("modo", "LEYENDO")).andExpect(status().isOk());
        como(ramiro, post("/api/libros/" + d + "/devolucion"), Map.of()).andExpect(status().isOk());
        assertThat(espacioAntes(d)).isTrue();
        // Se borra D, la tanda queda vacía: el espacio pasa a E (que ya lo tenía)
        como(ramiro, delete("/api/libros/" + d)).andExpect(status().isNoContent());
        assertThat(espacioAntes(e)).isTrue();
        // Editar sin cambiar de estante no lo mueve; dejar a E sin lugar le saca el espacio
        como(ramiro, put("/api/libros/" + e), libro("E editado " + sfx, estante1)).andExpect(status().isOk());
        assertThat(espacioAntes(e)).isTrue();
        estante = leer(ordenar(estante1, a, b).andExpect(status().isOk()));
        assertThat(espacios(estante)).containsOnly("false");

        // Un espacio antes de un libro que no está en el orden: error
        ordenarConEspacios(estante1, List.of(a, b), List.of(e)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.espacios").value("Cada espacio tiene que estar antes de un libro del orden"));
    }

    // ── Helpers ──────────────────────────────────────────────────────────────

    private ResultActions ordenarConEspacios(long idUbicacion, List<Long> libros, List<Long> espacios) throws Exception {
        return enviar(put("/api/bibliotecas/estantes/" + idUbicacion + "/orden"), Map.of("libros", libros, "espacios", espacios));
    }

    private boolean espacioAntes(long idLibro) throws Exception {
        return leer(mvc.perform(get("/api/libros/" + idLibro))).get("espacioAntes").asBoolean();
    }

    private static List<String> espacios(JsonNode libros) {
        List<String> r = new ArrayList<>();
        libros.forEach(l -> r.add(l.get("espacioAntes").asText()));
        return r;
    }

    private ResultActions ordenar(long idUbicacion, long... libros) throws Exception {
        List<Long> ids = new ArrayList<>();
        for (long l : libros) ids.add(l);
        return enviar(put("/api/bibliotecas/estantes/" + idUbicacion + "/orden"), Map.of("libros", ids));
    }

    private ResultActions enviar(MockHttpServletRequestBuilder req, Object body) throws Exception {
        return mvc.perform(req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)));
    }

    private ResultActions como(long perfil, MockHttpServletRequestBuilder req) throws Exception {
        return mvc.perform(req.header(PERFIL, perfil));
    }

    private ResultActions como(long perfil, MockHttpServletRequestBuilder req, Object body) throws Exception {
        return mvc.perform(req.header(PERFIL, perfil).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)));
    }

    private Map<String, Object> libro(String titulo, long ubicacionId) {
        Map<String, Object> m = new HashMap<>();
        m.put("titulo", titulo);
        m.put("paginas", 300);
        m.put("ubicacionId", ubicacionId);
        m.put("autores", List.of(Map.of("nombre", "Julio Cortázar", "sexo", "M", "paisNombre", "Argentina")));
        m.put("generos", List.of(Map.of("descripcion", "Novela")));
        m.put("editoriales", List.of(Map.of("nombre", "Sudamericana", "paisNombre", "Argentina")));
        return m;
    }

    private long crearLibro(String titulo, long ubicacionId) throws Exception {
        return leer(como(ramiro, post("/api/libros"), libro(titulo, ubicacionId)).andExpect(status().isCreated())).get("idLibro").asLong();
    }

    private String posicion(long idLibro) throws Exception {
        return leer(mvc.perform(get("/api/libros/" + idLibro))).get("posicion").asText();
    }

    private static List<String> titulos(JsonNode libros) {
        List<String> r = new ArrayList<>();
        libros.forEach(l -> r.add(l.get("titulo").asText()));
        return r;
    }

    private static List<String> posiciones(JsonNode libros) {
        List<String> r = new ArrayList<>();
        libros.forEach(l -> r.add(l.get("posicion").asText()));
        return r;
    }

    private JsonNode leer(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString());
    }
}
