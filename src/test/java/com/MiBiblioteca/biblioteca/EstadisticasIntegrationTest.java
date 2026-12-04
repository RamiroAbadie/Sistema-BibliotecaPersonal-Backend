package com.MiBiblioteca.biblioteca;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.MiBiblioteca.biblioteca.support.IntegrationTestBase;
import com.fasterxml.jackson.databind.JsonNode;

/**
 * Estadísticas contra un MySQL real. La base se comparte con otras clases de
 * test: los totales se comparan antes/después, lo propio se busca por ID y
 * los récords globales se contrastan con la misma cuenta hecha en SQL.
 */
class EstadisticasIntegrationTest extends IntegrationTestBase {

    private String sfx;
    private long ana, bruno, ceci;
    private long idBiblioteca;
    private final Map<Integer, Long> estante = new HashMap<>();

    @BeforeEach
    void prepararCasa() throws Exception {
        sfx = UUID.randomUUID().toString().substring(0, 6);
        ana = crearPerfil("Ana " + sfx);
        bruno = crearPerfil("Bruno " + sfx);
        ceci = crearPerfil("Ceci " + sfx);
        JsonNode bib = leer(como(ana, post("/api/bibliotecas"), Map.of("nombre", "Estudio " + sfx, "cantidadEstantes", 3))
                .andExpect(status().isCreated()));
        idBiblioteca = bib.get("idBiblioteca").asLong();
        bib.get("estantes").forEach(e -> estante.put(e.get("estante").asInt(), e.get("idUbicacion").asLong()));
    }

    @Test
    void calculaLosNumerosDeLaBibliotecaYDeCadaPerfil() throws Exception {
        JsonNode antes = estadisticas();

        String narnia = "Narnia " + sfx;
        long nandu = crearLibro("Ñandú " + sfx, 150, 1,
                Map.of("nombre", "Autora " + sfx, "sexo", "F", "paisNombre", narnia));
        long quien = crearLibro("¿Quién " + sfx + "?", 600, 1,
                Map.of("nombre", "Autor " + sfx, "sexo", "M", "paisNombre", narnia));
        long zeta = crearLibro("Zeta " + sfx, 50, 1,
                Map.of("nombre", "Anónimo " + sfx, "sexo", "M", "paisNombre", "-"));
        // Autor de los datos viejos: con el país de relleno y sin sexo (hoy la API lo exige)
        jdbc.update("update autor set sexo = null where nombre = ?", "Anónimo " + sfx);

        // Leídos: el Ñandú lo leyeron los tres, ¿Quién? solo Ana
        for (long perfil : List.of(ana, bruno, ceci)) marcarLeido(perfil, nandu);
        marcarLeido(ana, quien);
        // Dos deseados de Ana
        for (String t : List.of("Deseo A " + sfx, "Deseo B " + sfx)) {
            mvc.perform(post("/api/deseados/" + ana).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("titulo", t))))
                    .andExpect(status().is2xxSuccessful());
        }
        // Bruno muda Zeta cinco veces (termina en el estante 2); Ana saca ¿Quién? para leerlo
        for (int destino : List.of(2, 1, 2, 1, 2)) mover(bruno, zeta, destino);
        como(ana, post("/api/libros/" + quien + "/salida"), Map.of("modo", "LEYENDO", "clientRequestId", UUID.randomUUID().toString()))
                .andExpect(status().isOk());

        JsonNode despues = estadisticas();

        // ── Totales y panorama ──
        assertThat(delta(antes, despues, "/totales/libros")).isEqualTo(3);
        assertThat(delta(antes, despues, "/totales/paginas")).isEqualTo(800);
        assertThat(delta(antes, despues, "/totales/librosConPaginas")).isEqualTo(3);
        assertThat(despues.at("/totales/muebles").asLong()).isEqualTo(contar("biblioteca"));
        assertThat(despues.at("/totales/estantes").asLong()).isEqualTo(contar("ubicacion"));
        assertThat(delta(antes, despues, "/pendientes/leidos")).isEqualTo(2);
        assertThat(delta(antes, despues, "/pendientes/sinLeer")).isEqualTo(1);
        assertThat(delta(antes, despues, "/pendientes/paginasSinLeer")).isEqualTo(50);

        // El país de relleno «-» no cuenta como país
        JsonNode pais = buscar(despues.get("paises"), p -> p.get("nombre").asText().equals(narnia));
        assertThat(pais.get("autores").asLong()).isEqualTo(2);
        assertThat(pais.get("libros").asLong()).isEqualTo(2);
        assertThat(despues.get("paises")).noneMatch(p -> p.get("nombre").asText().equals("-"));
        assertThat(delta(antes, despues, "/totales/paises")).isEqualTo(1);

        assertThat(delta(antes, despues, "/sexo/autoras")).isEqualTo(1);
        assertThat(delta(antes, despues, "/sexo/autores")).isEqualTo(1);
        assertThat(delta(antes, despues, "/sexo/sinDato")).isEqualTo(1);
        assertThat(delta(antes, despues, "/sexo/librosDeAutoras")).isEqualTo(1);

        assertThat(delta(antes, despues, "/largos/0/libros")).isEqualTo(1);  // menos de 100
        assertThat(delta(antes, despues, "/largos/1/libros")).isEqualTo(1);  // 100 a 199
        assertThat(delta(antes, despues, "/largos/4/libros")).isEqualTo(1);  // 500 o más
        assertThat(despues.at("/largos/0/etiqueta").asText()).isEqualTo("Menos de 100");
        assertThat(despues.at("/largos/4/etiqueta").asText()).isEqualTo("500 o más");

        // El que está afuera sigue contando en su estante habitual
        JsonNode mueble = buscar(despues.get("muebles"), m -> m.get("idBiblioteca").asLong() == idBiblioteca);
        assertThat(mueble.get("libros").asLong()).isEqualTo(3);
        assertThat(mueble.get("fuera").asLong()).isEqualTo(1);
        assertThat(mueble.get("estantes").asInt()).isEqualTo(3);
        assertThat(mueble.get("estantesVacios").asInt()).isEqualTo(1);
        assertThat(mueble.at("/masLleno/idUbicacion").asLong()).isEqualTo(estante.get(1));
        assertThat(mueble.at("/masLleno/libros").asLong()).isEqualTo(2);
        assertThat(mueble.at("/masLleno/etiqueta").asText()).isEqualTo("Estante 1");

        assertThat(delta(antes, despues, "/afuera/total")).isEqualTo(1);
        assertThat(delta(antes, despues, "/afuera/leyendo")).isEqualTo(1);

        assertThat(delta(antes, despues, "/porCompletar/autoresSinPais/total")).isEqualTo(1);
        assertThat(delta(antes, despues, "/porCompletar/autoresSinSexo/total")).isEqualTo(1);

        // ── Familia ──
        JsonNode pAna = perfil(despues, ana);
        assertThat(pAna.get("leidos").asLong()).isEqualTo(2);
        assertThat(pAna.get("paginasLeidas").asLong()).isEqualTo(750);
        assertThat(pAna.get("deseados").asLong()).isEqualTo(2);
        assertThat(pAna.get("movimientos").asLong()).isEqualTo(4); // 3 altas + 1 salida
        assertThat(pAna.get("lecturas").asLong()).isEqualTo(1);
        assertThat(pAna.get("tieneAhora").asLong()).isEqualTo(1);
        // Empate en libros: gana el de más páginas
        assertThat(pAna.at("/autorFavorito/nombre").asText()).isEqualTo("Autor " + sfx);
        JsonNode pBruno = perfil(despues, bruno);
        assertThat(pBruno.get("movimientos").asLong()).isEqualTo(5);
        assertThat(pBruno.get("leidos").asLong()).isEqualTo(1);
        assertThat(perfil(despues, ceci).get("deseados").asLong()).isZero();

        assertThat(compatibilidad(despues, ana, bruno).get("porcentaje").asInt()).isEqualTo(50);
        assertThat(compatibilidad(despues, ana, bruno).get("enComun").asLong()).isEqualTo(1);
        assertThat(compatibilidad(despues, bruno, ceci).get("porcentaje").asInt()).isEqualTo(100);

        assertThat(despues.at("/familia/masLeido/idLibro").asLong()).isEqualTo(nandu);
        List<Long> lectores = new ArrayList<>();
        despues.at("/familia/masLeido/lectores").forEach(p -> lectores.add(p.get("idUsuario").asLong()));
        assertThat(lectores).containsExactly(ana, bruno, ceci);

        // ── Récords: la misma cuenta, hecha en SQL ──
        assertThat(despues.at("/records/ladrillo/paginas").asInt())
                .isEqualTo(jdbc.queryForObject("select max(paginas) from libro", Integer.class));
        assertThat(despues.at("/records/folleto/paginas").asInt())
                .isEqualTo(jdbc.queryForObject("select min(paginas) from libro where paginas > 0", Integer.class));
        assertThat(despues.at("/records/trotamundos/veces").asLong()).isEqualTo(jdbc.queryForObject(
                "select max(c) from (select count(*) c from evento_libro where tipo = 'MOVIDO' and id_libro is not null group by id_libro) t",
                Long.class)).isGreaterThanOrEqualTo(5);
        long generos = contar("genero");
        long usados = jdbc.queryForObject("select count(distinct id_genero) from libro_genero", Long.class);
        assertThat(despues.at("/records/generosTotales").asLong()).isEqualTo(generos);
        assertThat(despues.at("/records/generosPorDescubrir").asLong()).isEqualTo(generos - usados);

        // ── Abecedario: el ¿ se saltea y la Ñ es su propia letra ──
        assertThat(letra(despues, "Ñ") - letra(antes, "Ñ")).isEqualTo(1);
        assertThat(letra(despues, "Q") - letra(antes, "Q")).isEqualTo(1);
        assertThat(letra(despues, "Z") - letra(antes, "Z")).isEqualTo(1);

        assertThat(delta(antes, despues, "/deseados/total")).isEqualTo(2);
    }

    @Test
    void cualquierPerfilVeLasEstadisticasSinMandarSuPerfil() throws Exception {
        mvc.perform(get("/api/estadisticas"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.abecedario.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(27)))
                .andExpect(jsonPath("$.abecedario[14].letra").value("Ñ"))
                .andExpect(jsonPath("$.familia.perfiles").isArray());
    }

    // ── Helpers ──────────────────────────────────────────────────────────────

    private JsonNode estadisticas() throws Exception {
        return leer(mvc.perform(get("/api/estadisticas")).andExpect(status().isOk()));
    }

    private static long delta(JsonNode antes, JsonNode despues, String ruta) {
        return despues.at(ruta).asLong() - antes.at(ruta).asLong();
    }

    private static long letra(JsonNode stats, String letra) {
        return buscar(stats.get("abecedario"), l -> l.get("letra").asText().equals(letra)).get("libros").asLong();
    }

    private static JsonNode perfil(JsonNode stats, long id) {
        return buscar(stats.at("/familia/perfiles"), p -> p.get("idUsuario").asLong() == id);
    }

    private static JsonNode compatibilidad(JsonNode stats, long a, long b) {
        return buscar(stats.at("/familia/compatibilidad"),
                c -> c.at("/a/idUsuario").asLong() == a && c.at("/b/idUsuario").asLong() == b);
    }

    private static JsonNode buscar(JsonNode lista, Predicate<JsonNode> cumple) {
        for (JsonNode n : lista) if (cumple.test(n)) return n;
        throw new AssertionError("No está en la lista: " + lista);
    }

    private long crearLibro(String titulo, int paginas, int numeroEstante, Map<String, Object> autor) throws Exception {
        Map<String, Object> m = new HashMap<>();
        m.put("titulo", titulo);
        m.put("paginas", paginas);
        m.put("ubicacionId", estante.get(numeroEstante));
        m.put("autores", List.of(autor));
        m.put("generos", List.of(Map.of("descripcion", "Género " + sfx)));
        m.put("editoriales", List.of(Map.of("nombre", "Editorial " + sfx, "paisNombre", "Narnia " + sfx)));
        return leer(como(ana, post("/api/libros"), m).andExpect(status().isCreated())).get("idLibro").asLong();
    }

    private void marcarLeido(long perfil, long idLibro) throws Exception {
        mvc.perform(post("/api/usuarios/" + perfil + "/leidos/" + idLibro)).andExpect(status().is2xxSuccessful());
    }

    private void mover(long perfil, long idLibro, int numeroEstante) throws Exception {
        como(perfil, patch("/api/libros/" + idLibro + "/ubicacion"),
                Map.of("ubicacionId", estante.get(numeroEstante), "clientRequestId", UUID.randomUUID().toString()))
                .andExpect(status().isOk());
    }

    private ResultActions como(long perfil, MockHttpServletRequestBuilder req, Object body) throws Exception {
        return mvc.perform(req.header(PERFIL, perfil).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)));
    }

    private JsonNode leer(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString());
    }
}
