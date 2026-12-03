package com.MiBiblioteca.biblioteca;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import com.MiBiblioteca.biblioteca.support.IntegrationTestBase;
import com.fasterxml.jackson.databind.JsonNode;

class LibroApiIntegrationTest extends IntegrationTestBase {

    private long perfil;
    private long estanteA;
    private long estanteB;
    private long idBiblioteca;

    @BeforeEach
    void prepararBiblioteca() throws Exception {
        perfil = crearPerfil("Perfil " + UUID.randomUUID());
        JsonNode bib = leer(enviar("/api/bibliotecas", Map.of("nombre", "Living " + UUID.randomUUID(), "cantidadEstantes", 3))
                .andExpect(status().isCreated()));
        idBiblioteca = bib.get("idBiblioteca").asLong();
        estanteA = bib.get("estantes").get(0).get("idUbicacion").asLong();
        estanteB = bib.get("estantes").get(2).get("idUbicacion").asLong();
        assertThat(bib.get("estantes").get(2).get("estante").asInt()).isEqualTo(3);
    }

    @Test
    void creaLibroConAutorEditorialGeneroYPaisNuevosEnUnaSolaOperacion() throws Exception {
        long paisesAntes = contar("pais");
        Map<String, Object> body = libro("Rayuela", 600, estanteA,
                List.of(Map.of("nombre", "Julio Cortázar", "sexo", "M", "paisNombre", "Pais Nuevo " + UUID.randomUUID())),
                List.of(Map.of("descripcion", "Novela experimental")),
                List.of(Map.of("nombre", "Sudamericana Test", "paisNombre", "Argentina")));

        JsonNode creado = leer(enviar("/api/libros", body).andExpect(status().isCreated()));

        assertThat(creado.get("titulo").asText()).isEqualTo("Rayuela");
        assertThat(creado.at("/ubicacion/idUbicacion").asLong()).isEqualTo(estanteA);
        assertThat(creado.at("/ubicacion/estante").asInt()).isEqualTo(1);
        assertThat(creado.at("/autores/0/idAutor").isNumber()).isTrue();
        assertThat(creado.at("/autores/0/nombre").asText()).isEqualTo("Julio Cortázar");
        assertThat(creado.at("/editoriales/0/idEditorial").isNumber()).isTrue();
        assertThat(creado.at("/generos/0/descripcion").asText()).isEqualTo("Novela experimental");
        // Un país nuevo para el autor + "Argentina" (se crea una sola vez si no existía)
        assertThat(contar("pais")).isBetween(paisesAntes + 1, paisesAntes + 2);

        // Persistido: el GET devuelve lo mismo
        JsonNode leido = leer(mvc.perform(get("/api/libros/" + creado.get("idLibro").asLong())).andExpect(status().isOk()));
        assertThat(leido).isEqualTo(creado);
    }

    @Test
    void validacionDevuelveErroresPorCampo() throws Exception {
        Map<String, Object> vacio = new HashMap<>();
        vacio.put("titulo", " ");
        vacio.put("paginas", 0);
        vacio.put("autores", List.of());
        vacio.put("generos", List.of());
        vacio.put("editoriales", List.of());

        enviar("/api/libros", vacio)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDACION"))
                .andExpect(jsonPath("$.fieldErrors.titulo").value("Ingresá el título"))
                .andExpect(jsonPath("$.fieldErrors.paginas").exists())
                .andExpect(jsonPath("$.fieldErrors.ubicacionId").exists())
                .andExpect(jsonPath("$.fieldErrors.autores").value("Agregá al menos un autor o marcá el libro como sin autor"))
                .andExpect(jsonPath("$.fieldErrors.generos").exists())
                .andExpect(jsonPath("$.fieldErrors.editoriales").exists());
    }

    @Test
    void libroSinAutorSeGuardaSinAutoresYSeEditaAConAutor() throws Exception {
        long autores = contar("autor");
        Map<String, Object> body = libro("Constitución de la Nación Argentina", 120, estanteA,
                List.of(),
                List.of(Map.of("descripcion", "Novela")),
                List.of(Map.of("nombre", "Editorial Test", "paisNombre", "Argentina")));
        body.put("sinAutor", true);

        JsonNode creado = leer(enviar("/api/libros", body).andExpect(status().isCreated()));
        assertThat(creado.get("autores")).isEmpty();
        assertThat(creado.get("sinAutor").asBoolean()).isTrue();
        assertThat(contar("autor")).isEqualTo(autores); // no se crea ningún autor comodín

        // Sin la lista (null) también vale
        body.remove("autores");
        enviar("/api/libros", body).andExpect(status().isCreated());

        // Se le puede agregar un autor después: deja de ser "sin autor"
        Map<String, Object> conAutor = libro("Constitución de la Nación Argentina", 120, estanteA,
                List.of(Map.of("nombre", "Autora Agregada", "sexo", "F", "paisNombre", "Argentina")),
                List.of(Map.of("descripcion", "Novela")),
                List.of(Map.of("nombre", "Editorial Test", "paisNombre", "Argentina")));
        JsonNode editado = leer(mvc.perform(put("/api/libros/" + creado.get("idLibro").asLong()).header(PERFIL, perfil)
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(conAutor)))
                .andExpect(status().isOk()));
        assertThat(editado.get("sinAutor").asBoolean()).isFalse();
        assertThat(editado.at("/autores/0/nombre").asText()).isEqualTo("Autora Agregada");
    }

    @Test
    void sinAutorConAutoresEsError() throws Exception {
        long libros = contar("libro"), autores = contar("autor");
        Map<String, Object> body = libro("Contradictorio", 10, estanteA,
                List.of(Map.of("nombre", "No debe quedar", "sexo", "M", "paisNombre", "Argentina")),
                List.of(Map.of("descripcion", "Novela")),
                List.of(Map.of("nombre", "Editorial Test", "paisNombre", "Argentina")));
        body.put("sinAutor", true);

        enviar("/api/libros", body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.autores")
                        .value("Marcaste el libro como sin autor: quitá los autores o desmarcá la opción"));
        assertThat(contar("libro")).isEqualTo(libros);
        assertThat(contar("autor")).isEqualTo(autores);
    }

    @Test
    void siUnaRelacionNuevaEsInvalidaNoSeCreaNada() throws Exception {
        long libros = contar("libro"), autores = contar("autor"), editoriales = contar("editorial"),
             generos = contar("genero"), paises = contar("pais");

        Map<String, Object> autorIncompleto = new HashMap<>();
        autorIncompleto.put("nombre", "Autor sin datos");
        Map<String, Object> body = libro("Libro roto", 100, estanteA,
                List.of(autorIncompleto),
                List.of(Map.of("descripcion", "Genero que no debe quedar " + UUID.randomUUID())),
                List.of(Map.of("nombre", "Editorial que no debe quedar", "paisNombre", "Pais que no debe quedar")));

        enviar("/api/libros", body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors['autores[0].sexo']").exists())
                .andExpect(jsonPath("$.fieldErrors['autores[0].pais']").exists());

        assertThat(contar("libro")).isEqualTo(libros);
        assertThat(contar("autor")).isEqualTo(autores);
        assertThat(contar("editorial")).isEqualTo(editoriales);
        assertThat(contar("genero")).isEqualTo(generos);
        assertThat(contar("pais")).isEqualTo(paises);
    }

    @Test
    void idsInexistentesSonErrorYNoSeIgnoranEnSilencio() throws Exception {
        Map<String, Object> body = libro("Fantasma", 10, 999_999L,
                List.of(Map.of("idAutor", 999_999)),
                List.of(Map.of("idGenero", 999_999)),
                List.of(Map.of("idEditorial", 999_999)));
        enviar("/api/libros", body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.ubicacionId").exists())
                .andExpect(jsonPath("$.fieldErrors['autores[0]']").exists())
                .andExpect(jsonPath("$.fieldErrors['generos[0]']").exists())
                .andExpect(jsonPath("$.fieldErrors['editoriales[0]']").exists());
    }

    @Test
    void sexoInvalidoEsCuerpoInvalido() throws Exception {
        Map<String, Object> body = libro("X", 10, estanteA,
                List.of(Map.of("nombre", "Alguien", "sexo", "X", "paisNombre", "Argentina")),
                List.of(Map.of("descripcion", "Novela")),
                List.of(Map.of("nombre", "Ed", "paisNombre", "Argentina")));
        enviar("/api/libros", body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("CUERPO_INVALIDO"))
                .andExpect(jsonPath("$.message").value("El sexo debe ser 'M' o 'F'"));
    }

    @Test
    void mismoClientRequestIdNoDuplicaAunqueLleguenDosEnviosALaVez() throws Exception {
        String clave = UUID.randomUUID().toString();
        Map<String, Object> body = new HashMap<>(libroSimple("Doble toque", estanteA));
        body.put("clientRequestId", clave);
        long antes = contar("libro");

        ExecutorService pool = Executors.newFixedThreadPool(2);
        List<Callable<JsonNode>> envios = new ArrayList<>();
        for (int i = 0; i < 2; i++) envios.add(() -> leer(enviar("/api/libros", body).andExpect(status().isCreated())));
        List<Long> ids = new ArrayList<>();
        for (Future<JsonNode> f : pool.invokeAll(envios)) ids.add(f.get().get("idLibro").asLong());
        pool.shutdown();

        // Un tercer envío secuencial (reintento) también devuelve el mismo libro
        ids.add(leer(enviar("/api/libros", body)).get("idLibro").asLong());

        assertThat(ids).containsOnly(ids.get(0));
        assertThat(contar("libro")).isEqualTo(antes + 1);
    }

    @Test
    void editarUsaIdsYMoverCambiaSoloElEstante() throws Exception {
        JsonNode creado = leer(enviar("/api/libros", libroSimple("Original", estanteA)));
        long id = creado.get("idLibro").asLong();
        long idAutor = creado.at("/autores/0/idAutor").asLong();

        // Homónimo: otro autor con el mismo nombre. La edición por ID no se confunde.
        JsonNode homonimo = leer(enviar("/api/libros", libroSimple("Otro", estanteA))).at("/autores/0");
        assertThat(homonimo.get("nombre").asText()).isEqualTo(creado.at("/autores/0/nombre").asText());

        Map<String, Object> edicion = libro("Editado", 321, estanteA,
                List.of(Map.of("idAutor", idAutor)),
                List.of(Map.of("idGenero", creado.at("/generos/0/idGenero").asLong())),
                List.of(Map.of("idEditorial", creado.at("/editoriales/0/idEditorial").asLong())));
        JsonNode editado = leer(mvc.perform(put("/api/libros/" + id).header(PERFIL, perfil).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(edicion))).andExpect(status().isOk()));
        assertThat(editado.get("titulo").asText()).isEqualTo("Editado");
        assertThat(editado.at("/autores/0/idAutor").asLong()).isEqualTo(idAutor);

        // PUT parcial (como hacía el viejo updateBookLocation) NO cumple el contrato: 400
        mvc.perform(put("/api/libros/" + id).header(PERFIL, perfil).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ubicacionId\":" + estanteB + "}"))
                .andExpect(status().isBadRequest());

        // El contrato correcto para mover es PATCH /ubicacion
        JsonNode movido = leer(mvc.perform(patch("/api/libros/" + id + "/ubicacion").header(PERFIL, perfil).contentType(MediaType.APPLICATION_JSON)
                .content("{\"ubicacionId\":" + estanteB + "}")).andExpect(status().isOk()));
        assertThat(movido.at("/ubicacion/idUbicacion").asLong()).isEqualTo(estanteB);
        assertThat(movido.get("titulo").asText()).isEqualTo("Editado");
        assertThat(movido.at("/autores/0/idAutor").asLong()).isEqualTo(idAutor);

        mvc.perform(patch("/api/libros/" + id + "/ubicacion").header(PERFIL, perfil).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ubicacionId\":999999}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.ubicacionId").exists());
    }

    @Test
    void inexistenteEs404() throws Exception {
        mvc.perform(get("/api/libros/987654"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NO_ENCONTRADO"))
                .andExpect(jsonPath("$.message").value("Libro no encontrado"));
        mvc.perform(get("/api/autores/987654")).andExpect(status().isNotFound());
        mvc.perform(delete("/api/libros/987654").header(PERFIL, perfil)).andExpect(status().isNotFound());
        mvc.perform(delete("/api/deseados/987654")).andExpect(status().isNotFound());
        mvc.perform(get("/api/libros/abc")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/no-existe")).andExpect(status().isNotFound());
    }

    @Test
    void borrarLibroLeidoLoQuitaDeLeidos() throws Exception {
        long id = leer(enviar("/api/libros", libroSimple("Leído y borrado", estanteA))).get("idLibro").asLong();
        long usuario = crearPerfil("Lectora");
        mvc.perform(post("/api/usuarios/" + usuario + "/leidos/" + id)).andExpect(status().isOk());
        mvc.perform(post("/api/usuarios/" + usuario + "/leidos/" + id)).andExpect(status().isOk()); // sin duplicar

        mvc.perform(delete("/api/libros/" + id).header(PERFIL, perfil)).andExpect(status().isNoContent());
        mvc.perform(get("/api/libros/" + id)).andExpect(status().isNotFound());
        assertThat(jdbc.queryForObject("select count(*) from usuario_libro_leido where id_libro = ?", Long.class, id)).isZero();
    }

    @Test
    void bibliotecasNoPierdenLibrosAlAchicarseNiBorrarse() throws Exception {
        enviar("/api/libros", libroSimple("En el estante 3", estanteB)).andExpect(status().isCreated());

        // Achicar a 2 estantes dejaría afuera el estante 3, que tiene un libro
        mvc.perform(put("/api/bibliotecas/" + idBiblioteca).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\":\"Renombrada " + UUID.randomUUID() + "\",\"cantidadEstantes\":2}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("El estante 3 tiene libros. Movelos antes de quitar estantes."));
        mvc.perform(delete("/api/bibliotecas/" + idBiblioteca)).andExpect(status().isConflict());

        // Agrandar sí se puede y conserva los IDs de los estantes existentes
        JsonNode agrandada = leer(mvc.perform(put("/api/bibliotecas/" + idBiblioteca).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombre\":\"Grande " + UUID.randomUUID() + "\",\"cantidadEstantes\":5}")).andExpect(status().isOk()));
        assertThat(agrandada.get("estantes")).hasSize(5);
        assertThat(agrandada.at("/estantes/0/idUbicacion").asLong()).isEqualTo(estanteA);
        assertThat(agrandada.get("cantidadLibros").asLong()).isEqualTo(1);

        // Una vacía se borra con sus estantes
        long vacia = leer(enviar("/api/bibliotecas", Map.of("nombre", "Vacía " + UUID.randomUUID(), "cantidadEstantes", 2))).get("idBiblioteca").asLong();
        mvc.perform(delete("/api/bibliotecas/" + vacia)).andExpect(status().isNoContent());
    }

    @Test
    void borrarAutorConLibrosEsConflictoNo500() throws Exception {
        JsonNode creado = leer(enviar("/api/libros", libroSimple("Con autor", estanteA)));
        mvc.perform(delete("/api/autores/" + creado.at("/autores/0/idAutor").asLong()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICTO"));
    }

    // ── Helpers ──────────────────────────────────────────────────────────────

    private Map<String, Object> libroSimple(String titulo, long ubicacionId) {
        return libro(titulo, 100, ubicacionId,
                List.of(Map.of("nombre", "Autora Repetida", "sexo", "F", "paisNombre", "Argentina")),
                List.of(Map.of("descripcion", "Novela")),
                List.of(Map.of("nombre", "Editorial Test", "paisNombre", "Argentina")));
    }

    private static Map<String, Object> libro(String titulo, int paginas, long ubicacionId,
                                             List<?> autores, List<?> generos, List<?> editoriales) {
        Map<String, Object> m = new HashMap<>();
        m.put("titulo", titulo);
        m.put("paginas", paginas);
        m.put("ubicacionId", ubicacionId);
        m.put("autores", autores);
        m.put("generos", generos);
        m.put("editoriales", editoriales);
        return m;
    }

    private ResultActions enviar(String url, Object body) throws Exception {
        return mvc.perform(post(url)
                .header(PERFIL, perfil)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)));
    }

    private JsonNode leer(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString());
    }
}
