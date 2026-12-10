package com.MiBiblioteca.biblioteca.support;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.MySQLContainer;

import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Base de los tests de integración: un MySQL real (misma versión que en
 * Docker Compose) que arranca vacío, por lo que Flyway aplica V1 + V2, y un
 * OpenAI falso. El contenedor se comparte entre clases (patrón singleton):
 * los tests no deben suponer una base vacía, sino comparar antes/después.
 */
@SpringBootTest
@AutoConfigureMockMvc
public abstract class IntegrationTestBase {

    public static final String MYSQL_IMAGE = "mysql:8.4.7";
    public static final String CLAVE_FALSA = "sk-test-CLAVE-SECRETA-123";

    protected static final MySQLContainer<?> MYSQL = new MySQLContainer<>(MYSQL_IMAGE);
    protected static final FakeOpenAiServer OPENAI = new FakeOpenAiServer();

    static {
        MYSQL.start();
    }

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", MYSQL::getJdbcUrl);
        r.add("spring.datasource.username", MYSQL::getUsername);
        r.add("spring.datasource.password", MYSQL::getPassword);
        r.add("openai.api-key", () -> CLAVE_FALSA);
        r.add("openai.model", () -> "modelo-de-prueba");
        r.add("openai.base-url", OPENAI::baseUrl);
        r.add("openai.timeout", () -> "2s");
        r.add("app.foto.max-size", () -> "1MB");
        r.add("spring.servlet.multipart.max-file-size", () -> "2MB");
        r.add("app.foto.historial", () -> "10");
        r.add("app.foto.simultaneos", () -> "2");
        r.add("app.foto.espera-reintento", () -> "200ms");
    }

    @Autowired protected MockMvc mvc;
    @Autowired protected ObjectMapper json;
    @Autowired protected JdbcTemplate jdbc;

    /** Header con el perfil activo que registra la actividad. */
    public static final String PERFIL = "X-Perfil-Id";

    protected long contar(String tabla) {
        return jdbc.queryForObject("select count(*) from " + tabla, Long.class);
    }

    /** Un perfil de prueba insertado directo en la base (no hay alta pública de perfiles). */
    protected long crearPerfil(String nombre) {
        jdbc.update("insert into usuario (nombre) values (?)", nombre);
        return jdbc.queryForObject("select max(id_usuario) from usuario where nombre = ?", Long.class, nombre);
    }
}
