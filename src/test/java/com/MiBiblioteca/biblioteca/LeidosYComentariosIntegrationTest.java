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
 * «Ya lo leí» a la vista de toda la casa y comentarios por libro, contra un
 * MySQL real. Los nombres llevan un sufijo porque la base se comparte.
 */
class LeidosYComentariosIntegrationTest extends IntegrationTestBase {

    private String sfx;
    private long ramiro, luli, teresa;
    private long estante1;

    @BeforeEach
    void prepararCasa() throws Exception {
        sfx = UUID.randomUUID().toString().substring(0, 6);
        ramiro = crearPerfil("Ramiro " + sfx);
        luli = crearPerfil("Luli " + sfx);
        teresa = crearPerfil("Teresa " + sfx);
        JsonNode bib = leer(como(ramiro, post("/api/bibliotecas"), Map.of("nombre", "Living " + sfx, "cantidadEstantes", 2))
                .andExpect(status().isCreated()));
        estante1 = bib.at("/estantes/0/idUbicacion").asLong();
    }

    // ── Leídos ───────────────────────────────────────────────────────────────

    @Test
    void marcarLeido_loVeTodaLaCasaYQuedaEnLaActividad() throws Exception {
        long id = crearLibro("Rayuela " + sfx);
        long version = leer(mvc.perform(get("/api/libros/" + id))).get("version").asLong();
        assertThat(leer(mvc.perform(get("/api/libros/" + id))).get("lectores")).isEmpty();

        JsonNode marcado = leer(como(luli, put("/api/libros/" + id + "/leido")).andExpect(status().isOk()));
        assertThat(nombres(marcado.get("lectores"))).containsExactly("Luli " + sfx);
        // No es un dato del ejemplar: una edición abierta en otro lado no choca
        assertThat(marcado.get("version").asLong()).isEqualTo(version);

        // Repetirlo (doble toque) no duplica nada
        como(luli, put("/api/libros/" + id + "/leido")).andExpect(status().isOk());
        assertThat(contarEventos(id, "LEIDO")).isEqualTo(1);

        // Ramiro lo ve en el libro y en el catálogo, y también lo marca
        assertThat(nombres(leer(mvc.perform(get("/api/libros/" + id))).get("lectores"))).containsExactly("Luli " + sfx);
        assertThat(nombres(buscarEnCatalogo("Rayuela " + sfx).get("lectores"))).containsExactly("Luli " + sfx);
        JsonNode dos = leer(como(ramiro, put("/api/libros/" + id + "/leido")).andExpect(status().isOk()));
        // En el orden de los perfiles, no en el que lo marcaron
        assertThat(nombres(dos.get("lectores"))).containsExactly("Ramiro " + sfx, "Luli " + sfx);

        // El evento: quién lo leyó y quién lo anotó
        JsonNode eventos = leer(mvc.perform(get("/api/libros/" + id + "/eventos")));
        assertThat(eventos.get(0).get("tipo").asText()).isEqualTo("LEIDO");
        assertThat(eventos.get(0).at("/tenedor/idUsuario").asLong()).isEqualTo(ramiro);
        assertThat(eventos.get(1).get("tipo").asText()).isEqualTo("LEIDO");
        assertThat(eventos.get(1).at("/actor/idUsuario").asLong()).isEqualTo(luli);
        assertThat(eventos.get(1).at("/tenedor/idUsuario").asLong()).isEqualTo(luli);
        assertThat(leer(mvc.perform(get("/api/actividad?limite=200"))).findValues("idLibro").stream().filter(n -> n.asLong() == id).count())
                .isEqualTo(3);

        // Cuenta en los leídos de las estadísticas, pero no como movimiento
        JsonNode stat = perfilEnEstadisticas(luli);
        assertThat(stat.get("leidos").asLong()).isEqualTo(1);
        assertThat(stat.get("movimientos").asLong()).isZero();
    }

    @Test
    void desmarcarLeido_soloElPropioYBorraSuEvento() throws Exception {
        long id = crearLibro("Bestiario " + sfx);
        como(luli, put("/api/libros/" + id + "/leido")).andExpect(status().isOk());
        como(ramiro, put("/api/libros/" + id + "/leido")).andExpect(status().isOk());

        JsonNode quedo = leer(como(luli, delete("/api/libros/" + id + "/leido")).andExpect(status().isOk()));
        assertThat(nombres(quedo.get("lectores"))).containsExactly("Ramiro " + sfx);
        assertThat(contarEventos(id, "LEIDO")).isEqualTo(1);
        assertThat(jdbc.queryForObject("select id_tenedor from evento_libro where id_libro = ? and tipo = 'LEIDO'", Long.class, id))
                .isEqualTo(ramiro);

        // Desmarcar algo que no estaba marcado no cambia nada
        como(teresa, delete("/api/libros/" + id + "/leido")).andExpect(status().isOk());
        assertThat(nombres(leer(mvc.perform(get("/api/libros/" + id))).get("lectores"))).containsExactly("Ramiro " + sfx);
    }

    @Test
    void leido_necesitaPerfilYLibroExistentes() throws Exception {
        long id = crearLibro("Final del juego " + sfx);
        mvc.perform(put("/api/libros/" + id + "/leido")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PERFIL_REQUERIDO"));
        como(luli, put("/api/libros/999999999/leido")).andExpect(status().isNotFound());
    }

    @Test
    void devolverTerminado_anotaComoLectorAQuienLoTenia() throws Exception {
        long id = crearLibro("Los premios " + sfx);
        como(luli, post("/api/libros/" + id + "/salida"), Map.of("modo", "LEYENDO")).andExpect(status().isOk());

        String clave = UUID.randomUUID().toString();
        Map<String, Object> devolucion = Map.of("terminado", true, "clientRequestId", clave);
        JsonNode devuelto = leer(como(teresa, post("/api/libros/" + id + "/devolucion"), devolucion).andExpect(status().isOk()));
        assertThat(devuelto.get("estado").asText()).isEqualTo("EN_ESTANTE");
        assertThat(nombres(devuelto.get("lectores"))).containsExactly("Luli " + sfx);

        // Un reintento con la misma clave no anota nada de nuevo
        como(teresa, post("/api/libros/" + id + "/devolucion"), devolucion).andExpect(status().isOk());

        JsonNode eventos = leer(mvc.perform(get("/api/libros/" + id + "/eventos")));
        assertThat(tipos(eventos)).containsExactly("DEVUELTO", "LEIDO", "LEYENDO", "AGREGADO");
        assertThat(eventos.get(1).at("/actor/nombre").asText()).isEqualTo("Teresa " + sfx);
        assertThat(eventos.get(1).at("/tenedor/nombre").asText()).isEqualTo("Luli " + sfx);

        // Sin terminado, la devolución no anota leídos
        como(ramiro, post("/api/libros/" + id + "/salida"), Map.of("modo", "LEYENDO")).andExpect(status().isOk());
        JsonNode otra = leer(como(ramiro, post("/api/libros/" + id + "/devolucion"), Map.of()).andExpect(status().isOk()));
        assertThat(nombres(otra.get("lectores"))).containsExactly("Luli " + sfx);
    }

    // ── Comentarios ──────────────────────────────────────────────────────────

    @Test
    void comentarios_losLeeCualquieraEnOrdenYSoloElAutorLosCambia() throws Exception {
        long id = crearLibro("Rayuela " + sfx);
        assertThat(leer(mvc.perform(get("/api/libros/" + id + "/comentarios")).andExpect(status().isOk()))).isEmpty();

        JsonNode primero = leer(como(luli, post("/api/libros/" + id + "/comentarios"),
                Map.of("texto", "  Empezalo por el capítulo 73.  \r\n\r\n\r\n\r\nSe puede leer   de dos maneras. ", "spoiler", false))
                .andExpect(status().isCreated()));
        assertThat(primero.get("texto").asText()).isEqualTo("Empezalo por el capítulo 73.\n\nSe puede leer de dos maneras.");
        assertThat(primero.at("/autor/idUsuario").asLong()).isEqualTo(luli);
        assertThat(primero.at("/autor/nombre").asText()).isEqualTo("Luli " + sfx);
        assertThat(primero.get("spoiler").asBoolean()).isFalse();
        assertThat(primero.get("editado").isNull()).isTrue();
        long idPrimero = primero.get("idComentario").asLong();

        como(ramiro, post("/api/libros/" + id + "/comentarios"), Map.of("texto", "La Maga no aparece al final", "spoiler", true))
                .andExpect(status().isCreated());

        // Cualquiera los lee, del más viejo al más nuevo
        JsonNode lista = leer(mvc.perform(get("/api/libros/" + id + "/comentarios")).andExpect(status().isOk()));
        assertThat(lista).hasSize(2);
        assertThat(lista.get(0).get("idComentario").asLong()).isEqualTo(idPrimero);
        assertThat(lista.get(1).get("spoiler").asBoolean()).isTrue();

        // Ramiro no puede editar ni borrar el de Luli
        como(ramiro, put("/api/libros/" + id + "/comentarios/" + idPrimero), Map.of("texto", "otra cosa"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NO_PERMITIDO"))
                .andExpect(jsonPath("$.message").value("Solo Luli " + sfx + " puede editar este comentario."));
        como(ramiro, delete("/api/libros/" + id + "/comentarios/" + idPrimero)).andExpect(status().isForbidden());

        // Luli sí: queda la fecha de edición
        JsonNode editado = leer(como(luli, put("/api/libros/" + id + "/comentarios/" + idPrimero),
                Map.of("texto", "Empezalo por el capítulo 73.", "spoiler", true)).andExpect(status().isOk()));
        assertThat(editado.get("texto").asText()).isEqualTo("Empezalo por el capítulo 73.");
        assertThat(editado.get("spoiler").asBoolean()).isTrue();
        assertThat(editado.get("editado").isNull()).isFalse();

        como(luli, delete("/api/libros/" + id + "/comentarios/" + idPrimero)).andExpect(status().isNoContent());
        assertThat(leer(mvc.perform(get("/api/libros/" + id + "/comentarios")))).hasSize(1);
        como(luli, delete("/api/libros/" + id + "/comentarios/" + idPrimero)).andExpect(status().isNotFound());
    }

    @Test
    void comentarios_validacionPerfilEIdempotencia() throws Exception {
        long id = crearLibro("Historias de cronopios " + sfx);
        como(luli, post("/api/libros/" + id + "/comentarios"), Map.of("texto", "   \n  "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.texto").exists());
        como(luli, post("/api/libros/" + id + "/comentarios"), Map.of("texto", "x".repeat(2001)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.texto").value("El comentario puede tener hasta 2000 caracteres"));
        mvc.perform(post("/api/libros/" + id + "/comentarios").contentType(MediaType.APPLICATION_JSON).content("{\"texto\":\"hola\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PERFIL_REQUERIDO"));
        como(luli, post("/api/libros/999999999/comentarios"), Map.of("texto", "hola")).andExpect(status().isNotFound());
        mvc.perform(get("/api/libros/999999999/comentarios")).andExpect(status().isNotFound());

        // Un reintento con la misma clave devuelve el mismo comentario
        Map<String, Object> body = Map.of("texto", "Muy lindo", "clientRequestId", UUID.randomUUID().toString());
        long a = leer(como(luli, post("/api/libros/" + id + "/comentarios"), body)).get("idComentario").asLong();
        long b = leer(como(luli, post("/api/libros/" + id + "/comentarios"), body)).get("idComentario").asLong();
        assertThat(a).isEqualTo(b);
        assertThat(leer(mvc.perform(get("/api/libros/" + id + "/comentarios")))).hasSize(1);

        // Un comentario solo se encuentra desde su libro
        long otro = crearLibro("Otro " + sfx);
        como(luli, put("/api/libros/" + otro + "/comentarios/" + a), Map.of("texto", "x")).andExpect(status().isNotFound());
    }

    @Test
    void borrarElLibro_seLlevaSusComentariosYLeidos() throws Exception {
        long id = crearLibro("Octaedro " + sfx);
        como(luli, post("/api/libros/" + id + "/comentarios"), Map.of("texto", "Cortito")).andExpect(status().isCreated());
        como(luli, put("/api/libros/" + id + "/leido")).andExpect(status().isOk());

        como(ramiro, delete("/api/libros/" + id)).andExpect(status().isNoContent());
        assertThat(jdbc.queryForObject("select count(*) from comentario_libro where id_libro = ?", Long.class, id)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from usuario_libro_leido where id_libro = ?", Long.class, id)).isZero();
    }

    // ── Helpers ──────────────────────────────────────────────────────────────

    private ResultActions como(long perfil, MockHttpServletRequestBuilder req) throws Exception {
        return mvc.perform(req.header(PERFIL, perfil));
    }

    private ResultActions como(long perfil, MockHttpServletRequestBuilder req, Object body) throws Exception {
        return mvc.perform(req.header(PERFIL, perfil).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)));
    }

    private long crearLibro(String titulo) throws Exception {
        Map<String, Object> m = new HashMap<>();
        m.put("titulo", titulo);
        m.put("paginas", 300);
        m.put("ubicacionId", estante1);
        m.put("autores", List.of(Map.of("nombre", "Julio Cortázar", "sexo", "M", "paisNombre", "Argentina")));
        m.put("generos", List.of(Map.of("descripcion", "Novela")));
        m.put("editoriales", List.of(Map.of("nombre", "Sudamericana", "paisNombre", "Argentina")));
        return leer(como(ramiro, post("/api/libros"), m).andExpect(status().isCreated())).get("idLibro").asLong();
    }

    private JsonNode buscarEnCatalogo(String titulo) throws Exception {
        for (JsonNode l : leer(mvc.perform(get("/api/libros")))) if (l.get("titulo").asText().equals(titulo)) return l;
        throw new AssertionError("No está en el catálogo: " + titulo);
    }

    private JsonNode perfilEnEstadisticas(long idUsuario) throws Exception {
        for (JsonNode p : leer(mvc.perform(get("/api/estadisticas"))).at("/familia/perfiles")) {
            if (p.get("idUsuario").asLong() == idUsuario) return p;
        }
        throw new AssertionError("No está en las estadísticas: " + idUsuario);
    }

    private long contarEventos(long idLibro, String tipo) {
        return jdbc.queryForObject("select count(*) from evento_libro where id_libro = ? and tipo = ?", Long.class, idLibro, tipo);
    }

    private static List<String> nombres(JsonNode perfiles) {
        List<String> r = new ArrayList<>();
        perfiles.forEach(p -> r.add(p.get("nombre").asText()));
        return r;
    }

    private static List<String> tipos(JsonNode eventos) {
        List<String> r = new ArrayList<>();
        eventos.forEach(e -> r.add(e.get("tipo").asText()));
        return r;
    }

    private JsonNode leer(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString());
    }
}
