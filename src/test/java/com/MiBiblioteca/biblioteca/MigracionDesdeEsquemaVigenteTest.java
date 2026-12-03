package com.MiBiblioteca.biblioteca;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.MySQLContainer;

import com.MiBiblioteca.biblioteca.support.IntegrationTestBase;

/**
 * Una instalación que ya está en V5 (el esquema anterior a esta versión) con
 * libros, estantes, usuarios, leídos y deseos se actualiza a V6: todo queda
 * donde estaba, los libros en su estante, y el historial empieza vacío.
 */
class MigracionDesdeEsquemaVigenteTest {

    static final MySQLContainer<?> MYSQL = new MySQLContainer<>(IntegrationTestBase.MYSQL_IMAGE);
    static JdbcTemplate jdbc;

    @BeforeAll
    static void baseEnV5ConDatos() {
        MYSQL.start();
        DriverManagerDataSource ds = new DriverManagerDataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        jdbc = new JdbcTemplate(ds);
        flyway(ds, "5").migrate();

        jdbc.update("insert into pais (id_pais, nombre) values (1, 'Argentina')");
        jdbc.update("insert into autor (id_autor, nombre, id_pais, sexo) values (1, 'Julio Cortázar', 1, 'M')");
        jdbc.update("insert into editorial (id_editorial, nombre, id_pais) values (1, 'Sudamericana', 1)");
        jdbc.update("insert into biblioteca (id_biblioteca, nombre, orden) values (1, 'Living', 1)");
        jdbc.update("insert into ubicacion (id_ubicacion, id_biblioteca, estante) values (10, 1, 1), (11, 1, 2), (12, 1, 4)");
        jdbc.update("insert into libro (id_libro, titulo, id_ubicacion, paginas) values (1, 'Rayuela', 11, 600), (2, 'Bestiario', 12, null)");
        jdbc.update("insert into libro_autor (id_libro, id_autor) values (1, 1), (2, 1)");
        jdbc.update("insert into libro_editorial (id_libro, id_editorial) values (1, 1), (2, 1)");
        jdbc.update("insert into libro_genero (id_libro, id_genero) select 1, id_genero from genero where descripcion = 'Novela'");
        jdbc.update("insert into usuario (id_usuario, nombre) values (7, 'Luli'), (8, 'Teresa')");
        jdbc.update("insert into usuario_libro_leido (id_usuario, id_libro) values (7, 1)");
        jdbc.update("insert into deseado (titulo, autor, id_usuario) values ('Los premios', 'Cortázar', 8)");

        flyway(ds, "latest").migrate();
    }

    @AfterAll
    static void apagar() {
        MYSQL.stop();
    }

    @Test
    void conservaLibrosUbicacionesUsuariosYRelaciones() {
        assertThat(jdbc.queryForObject("select max(cast(version as unsigned)) from flyway_schema_history where success = 1", Integer.class))
                .isGreaterThanOrEqualTo(6);

        List<Map<String, Object>> libros = jdbc.queryForList(
                "select id_libro, id_ubicacion, estado, id_tenedor, fuera_desde, version from libro order by id_libro");
        assertThat(libros).hasSize(2);
        assertThat(libros).allSatisfy(l -> {
            assertThat(l.get("estado")).isEqualTo("EN_ESTANTE");
            assertThat(l.get("id_tenedor")).isNull();
            assertThat(l.get("fuera_desde")).isNull();
            assertThat(((Number) l.get("version")).longValue()).isZero();
        });
        assertThat(libros).extracting(l -> ((Number) l.get("id_ubicacion")).longValue()).containsExactly(11L, 12L);

        assertThat(jdbc.queryForObject("select count(*) from libro_autor", Long.class)).isEqualTo(2);
        assertThat(jdbc.queryForObject("select count(*) from libro_genero", Long.class)).isEqualTo(1);
        assertThat(jdbc.queryForList("select nombre from usuario order by id_usuario", String.class)).containsExactly("Luli", "Teresa");
        assertThat(jdbc.queryForObject("select count(*) from usuario_libro_leido where id_usuario = 7 and id_libro = 1", Long.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from deseado where id_usuario = 8", Long.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from evento_libro", Long.class)).isZero();
    }

    @Test
    void losEstantesExistentesQuedanEnUnaColumnaSinHuecos() {
        // V8: la biblioteca es de tipo BIBLIOTECA con la madera del tema, y los
        // estantes 1, 2 y 4 quedan apilados (filas 0, 1, 2) en una columna de 2 de ancho.
        assertThat(jdbc.queryForMap("select tipo, color from biblioteca where id_biblioteca = 1"))
                .containsEntry("tipo", "BIBLIOTECA").containsEntry("color", null);
        assertThat(jdbc.queryForList("select concat(estante, '@', columna, ',', fila, ' ', ancho, 'x', alto) from ubicacion where id_biblioteca = 1 order by estante", String.class))
                .containsExactly("1@0,0 2x1", "2@0,1 2x1", "4@0,2 2x1");
    }

    @Test
    void laBaseImpideUnaTenenciaIncoherente() {
        // Afuera sin responsable, o en el estante con alguien: lo rechaza la base aunque falle el código
        assertThatThrownBy(() -> jdbc.update("update libro set estado = 'LEYENDO' where id_libro = 2"))
                .hasMessageContaining("ck_libro_tenencia");
        assertThatThrownBy(() -> jdbc.update("update libro set id_tenedor = 7, fuera_desde = now() where id_libro = 2"))
                .hasMessageContaining("ck_libro_tenencia");
        assertThatThrownBy(() -> jdbc.update("update libro set estado = 'PERDIDO', id_tenedor = 7, fuera_desde = now() where id_libro = 2"))
                .hasMessageContaining("ck_libro_estado");
    }

    private static Flyway flyway(DriverManagerDataSource ds, String target) {
        return Flyway.configure().dataSource(ds).locations("classpath:db/migration").target(target).load();
    }
}
