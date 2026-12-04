package com.MiBiblioteca.biblioteca;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.MySQLContainer;

import com.MiBiblioteca.biblioteca.support.IntegrationTestBase;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Camino de migración de una biblioteca existente: base con el esquema
 * anterior (sin historial de Flyway) → arranca la app → Flyway la toma como
 * versión 1, aplica V2…V6 y la app funciona con los datos intactos. Arranca
 * con PERFILES configurados, como una instalación que se actualiza: el perfil
 * que ya existía se reutiliza con su ID y sus leídos.
 */
@SpringBootTest
@AutoConfigureMockMvc
class MigracionDesdeBaseExistenteTest {

    static final MySQLContainer<?> LEGACY = new MySQLContainer<>(IntegrationTestBase.MYSQL_IMAGE)
            .withInitScript("legacy/base-legacy.sql");

    static {
        LEGACY.start();
    }

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", LEGACY::getJdbcUrl);
        r.add("spring.datasource.username", LEGACY::getUsername);
        r.add("spring.datasource.password", LEGACY::getPassword);
        r.add("app.perfiles.nombres", () -> "Ramiro,Luli,Alejandro,Teresa");
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;

    @Test
    void migraBibliotecasYEstantesSinPerderLibros() throws Exception {
        // Flyway: línea base en 1 (no re-ejecuta V1 sobre la base existente) + V2
        List<String> versiones = jdbc.queryForList(
                "select concat(version, ':', type) from flyway_schema_history where success = 1 order by installed_rank", String.class);
        assertThat(versiones).startsWith("1:BASELINE").contains("2:SQL", "3:SQL", "4:SQL", "5:SQL", "6:SQL");

        // V3: géneros base sin duplicar los que ya existían ("Historia") ni tocar sus IDs
        assertThat(jdbc.queryForObject("select count(*) from genero where descripcion = 'Historia'", Long.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select id_genero from genero where descripcion = 'Historia'", Long.class)).isEqualTo(2);
        assertThat(jdbc.queryForObject("select count(*) from genero where descripcion = 'Thriller y suspenso'", Long.class)).isEqualTo(1);

        // V9: países base sin duplicar los que ya existían ("Argentina") ni tocar sus IDs; el relleno "-" queda
        assertThat(versiones).contains("9:SQL");
        assertThat(jdbc.queryForObject("select count(*) from pais where nombre = 'Argentina'", Long.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select id_pais from pais where nombre = 'Argentina'", Long.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from pais where nombre = 'Japón'", Long.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from pais where nombre = '-'", Long.class)).isEqualTo(1);

        assertThat(jdbc.queryForList("select nombre from biblioteca order by orden, id_biblioteca", String.class))
                .containsExactly("Ramiro #1", "Ramiro #2", "Oficina", "Oficina · escalera", "Mesa de luz");

        // Cada ubicación conserva su ID y queda como (biblioteca, estante)
        assertThat(estante(110)).isEqualTo("Ramiro #1/1");
        assertThat(estante(111)).isEqualTo("Ramiro #1/2");
        assertThat(estante(301)).isEqualTo("Ramiro #1/3");   // duplicada → no se fusiona
        assertThat(estante(303)).isEqualTo("Ramiro #2/4");   // espacios
        assertThat(estante(302)).isEqualTo("Ramiro #2/5");   // sin número → después del último
        assertThat(estante(229)).isEqualTo("Oficina/10");
        assertThat(estante(210)).isEqualTo("Oficina · escalera/1");
        assertThat(estante(300)).isEqualTo("Mesa de luz/1");

        // Los libros siguen ahí, con sus relaciones y en el mismo estante
        JsonNode libros = json.readTree(mvc.perform(get("/api/libros")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertThat(libros).hasSize(5);
        Map<Long, JsonNode> porId = new HashMap<>();
        libros.forEach(l -> porId.put(l.get("idLibro").asLong(), l));
        assertThat(porId.get(1L).at("/ubicacion/idUbicacion").asLong()).isEqualTo(111);
        assertThat(porId.get(1L).at("/ubicacion/biblioteca").asText()).isEqualTo("Ramiro #1");
        assertThat(porId.get(1L).get("generos")).hasSize(2);
        assertThat(porId.get(2L).at("/ubicacion/estante").asInt()).isEqualTo(3);
        assertThat(porId.get(4L).get("paginas").isNull()).isTrue();

        // V4: el autor comodín «Sin autor» desaparece y sus libros quedan sin autores
        assertThat(jdbc.queryForObject("select count(*) from autor where nombre = 'Sin autor'", Long.class)).isZero();
        assertThat(porId.get(2L).get("autores")).isEmpty();
        assertThat(porId.get(2L).get("sinAutor").asBoolean()).isTrue();
        assertThat(porId.get(3L).get("sinAutor").asBoolean()).isTrue();
        assertThat(porId.get(1L).at("/autores/0/nombre").asText()).isEqualTo("Pablo Giussani");
        assertThat(porId.get(1L).get("sinAutor").asBoolean()).isFalse();
        // El país «-» sigue: lo usa la editorial comodín
        assertThat(porId.get(2L).at("/editoriales/0/nombre").asText()).isEqualTo("Sin editorial");

        // V6: todos los libros en su estante registrado, sin tenencias y con el historial vacío
        assertThat(libros).allMatch(l -> l.get("estado").asText().equals("EN_ESTANTE") && l.get("tenedor").isNull());
        assertThat(jdbc.queryForObject("select count(*) from evento_libro", Long.class)).isZero();

        // Perfiles: el usuario que ya existía conserva su ID y sus leídos; se suman los nuevos en orden
        JsonNode perfiles = json.readTree(mvc.perform(get("/api/perfiles")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertThat(perfiles).extracting(p -> p.get("nombre").asText()).containsExactly("Ramiro", "Luli", "Alejandro", "Teresa");
        assertThat(perfiles.get(0).get("idUsuario").asLong()).isEqualTo(2);

        // Leídos sin duplicados y la tabla residual intacta
        assertThat(jdbc.queryForObject("select count(*) from usuario_libro_leido", Long.class)).isEqualTo(2);
        assertThat(jdbc.queryForObject("select count(*) from usuario_libro_leido where id_usuario = 2", Long.class)).isEqualTo(2);
        assertThat(jdbc.queryForObject("select count(*) from sysdiagrams", Long.class)).isEqualTo(1);

        // Después de migrar se pueden crear estantes nuevos (la PK ahora es AUTO_INCREMENT)
        JsonNode nueva = json.readTree(mvc.perform(post("/api/bibliotecas").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\":\"Pasillo\",\"cantidadEstantes\":2}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        assertThat(nueva.at("/estantes/0/idUbicacion").asLong()).isGreaterThan(303);
    }

    private String estante(long idUbicacion) {
        return jdbc.queryForObject(
                "select concat(b.nombre, '/', u.estante) from ubicacion u join biblioteca b using (id_biblioteca) where u.id_ubicacion = ?",
                String.class, idUbicacion);
    }
}
