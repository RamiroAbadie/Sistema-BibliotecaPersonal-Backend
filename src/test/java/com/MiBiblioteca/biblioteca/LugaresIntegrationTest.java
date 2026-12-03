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
 * Lugares que no son una columna de estantes iguales: mesas, cajas, muebles
 * de cubos o en escalera, estantes con nombre y color propios.
 */
class LugaresIntegrationTest extends IntegrationTestBase {

    private long perfil;
    private String sfx;

    @BeforeEach
    void preparar() {
        sfx = UUID.randomUUID().toString().substring(0, 6);
        perfil = crearPerfil("Perfil " + sfx);
    }

    @Test
    void unaBibliotecaClasicaEsUnaColumnaDeEstantesNumeradosDesdeAbajo() throws Exception {
        JsonNode b = leer(enviar(post("/api/bibliotecas"), Map.of("nombre", "Clásica " + sfx, "cantidadEstantes", 3))
                .andExpect(status().isCreated()));
        assertThat(b.get("tipo").asText()).isEqualTo("BIBLIOTECA");
        assertThat(b.get("color").isNull()).isTrue();
        assertThat(b.get("columnas").asInt()).isEqualTo(2);
        assertThat(b.get("filas").asInt()).isEqualTo(3);
        for (int i = 0; i < 3; i++) {
            JsonNode e = b.get("estantes").get(i);
            assertThat(e.get("estante").asInt()).isEqualTo(i + 1);
            assertThat(e.get("fila").asInt()).isEqualTo(i);
            assertThat(e.get("columna").asInt()).isZero();
            assertThat(e.get("ancho").asInt()).isEqualTo(2);
            assertThat(e.get("etiqueta").asText()).isEqualTo("Estante " + (i + 1));
        }

        // Agregar estantes con la cantidad los suma arriba, del mismo ancho
        JsonNode agrandada = leer(enviar(put("/api/bibliotecas/" + b.get("idBiblioteca").asLong()),
                Map.of("nombre", "Clásica " + sfx, "cantidadEstantes", 4)).andExpect(status().isOk()));
        JsonNode cuarto = agrandada.get("estantes").get(3);
        assertThat(cuarto.get("fila").asInt()).isEqualTo(3);
        assertThat(cuarto.get("ancho").asInt()).isEqualTo(2);
    }

    @Test
    void unaMesaDeUnaSolaSuperficieSeNombraSoloConElLugar() throws Exception {
        JsonNode mesa = leer(enviar(post("/api/bibliotecas"),
                Map.of("nombre", "Mesa ratona " + sfx, "tipo", "MESA", "color", "#3a2a1f", "cantidadEstantes", 1))
                .andExpect(status().isCreated()));
        assertThat(mesa.get("tipo").asText()).isEqualTo("MESA");
        assertThat(mesa.get("color").asText()).isEqualTo("#3A2A1F");
        assertThat(mesa.at("/estantes/0/etiqueta").isNull()).isTrue();
        long sobreLaMesa = mesa.at("/estantes/0/idUbicacion").asLong();

        long libro = crearLibro("Sobre la mesa " + sfx, sobreLaMesa);
        JsonNode l = leer(mvc.perform(get("/api/libros/" + libro)));
        assertThat(l.at("/ubicacion/tipo").asText()).isEqualTo("MESA");
        assertThat(l.at("/ubicacion/etiqueta").isNull()).isTrue();
        JsonNode agregado = leer(mvc.perform(get("/api/libros/" + libro + "/eventos"))).get(0);
        assertThat(agregado.at("/destino/biblioteca").asText()).isEqualTo("Mesa ratona " + sfx);
        assertThat(agregado.at("/destino/etiqueta").isNull()).isTrue();

        // Con un segundo nivel abajo, cada parte pasa a tener su nombre
        JsonNode dosNiveles = leer(enviar(put("/api/bibliotecas/" + mesa.get("idBiblioteca").asLong()), Map.of(
                "nombre", "Mesa ratona " + sfx, "tipo", "MESA",
                "estantes", List.of(
                        estante(sobreLaMesa, 0, 1, 3, 1, null, null),
                        estante(null, 0, 0, 3, 1, "Abajo", null))))
                .andExpect(status().isOk()));
        assertThat(dosNiveles.get("estantes")).extracting(e -> e.get("etiqueta").asText()).containsExactly("Abajo", "Nivel 2");
        assertThat(dosNiveles.at("/estantes/1/idUbicacion").asLong()).isEqualTo(sobreLaMesa);
        assertThat(dosNiveles.get("color").isNull()).isTrue(); // sin color vuelve a la madera del tema
    }

    @Test
    void unMuebleDeCubosSeNumeraDeAbajoALaIzquierdaYConservaLosLibrosAlRearmarse() throws Exception {
        // 2×2 cubos, cargados en cualquier orden
        JsonNode cubos = leer(enviar(post("/api/bibliotecas"), Map.of(
                "nombre", "Cubos " + sfx, "color", "#F4F1EA",
                "estantes", List.of(
                        estante(null, 1, 1, 1, 1, null, "#C0392B"),
                        estante(null, 0, 1, 1, 1, null, null),
                        estante(null, 1, 0, 1, 1, null, null),
                        estante(null, 0, 0, 1, 1, "Revistas", null))))
                .andExpect(status().isCreated()));
        assertThat(cubos.get("columnas").asInt()).isEqualTo(2);
        assertThat(cubos.get("filas").asInt()).isEqualTo(2);
        List<String> posiciones = new ArrayList<>();
        cubos.get("estantes").forEach(e -> posiciones.add(e.get("estante").asInt() + "@" + e.get("columna").asInt() + "," + e.get("fila").asInt()));
        assertThat(posiciones).containsExactly("1@0,0", "2@1,0", "3@0,1", "4@1,1");
        assertThat(cubos.at("/estantes/0/etiqueta").asText()).isEqualTo("Revistas");
        assertThat(cubos.at("/estantes/3/color").asText()).isEqualTo("#C0392B");

        Map<Integer, Long> id = new HashMap<>();
        cubos.get("estantes").forEach(e -> id.put(e.get("estante").asInt(), e.get("idUbicacion").asLong()));
        long libro = crearLibro("En el cubo 4 " + sfx, id.get(4));
        long idBib = cubos.get("idBiblioteca").asLong();

        // Se unen los dos de abajo (vacíos) en un estante ancho y el de arriba a la
        // derecha (con el libro) pasa a ocupar toda la fila de arriba: no se pierde nada.
        JsonNode rearmado = leer(enviar(put("/api/bibliotecas/" + idBib), Map.of(
                "nombre", "Cubos " + sfx, "color", "#F4F1EA",
                "estantes", List.of(
                        estante(id.get(1), 0, 0, 2, 1, null, null),
                        estante(id.get(4), 0, 1, 2, 2, null, null))))
                .andExpect(status().isOk()));
        assertThat(rearmado.get("estantes")).hasSize(2);
        assertThat(rearmado.at("/estantes/1/idUbicacion").asLong()).isEqualTo(id.get(4));
        assertThat(rearmado.at("/estantes/1/estante").asInt()).isEqualTo(2);
        assertThat(rearmado.at("/estantes/1/alto").asInt()).isEqualTo(2);
        assertThat(rearmado.at("/estantes/1/cantidadLibros").asLong()).isEqualTo(1);
        assertThat(rearmado.get("filas").asInt()).isEqualTo(3);
        JsonNode l = leer(mvc.perform(get("/api/libros/" + libro)));
        assertThat(l.at("/ubicacion/idUbicacion").asLong()).isEqualTo(id.get(4));
        assertThat(l.at("/ubicacion/etiqueta").asText()).isEqualTo("Estante 2");

        // Quitar el estante que tiene el libro no se puede
        enviar(put("/api/bibliotecas/" + idBib), Map.of(
                "nombre", "Cubos " + sfx,
                "estantes", List.of(estante(id.get(1), 0, 0, 2, 1, null, null))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("El estante 2 tiene libros. Movelos antes de quitar estantes."));
    }

    @Test
    void laFormaSeValida() throws Exception {
        // Encimados
        enviar(post("/api/bibliotecas"), Map.of("nombre", "Encimada " + sfx, "estantes", List.of(
                estante(null, 0, 0, 2, 1, null, null),
                estante(null, 1, 0, 2, 1, null, null))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.estantes").value("Hay estantes encimados: revisá la forma"));
        // Fuera de la grilla
        enviar(post("/api/bibliotecas"), Map.of("nombre", "Enorme " + sfx, "estantes", List.of(
                estante(null, 11, 0, 2, 1, null, null))))
                .andExpect(status().isBadRequest());
        // Color inválido
        enviar(post("/api/bibliotecas"), Map.of("nombre", "Pintada " + sfx, "color", "rojo", "cantidadEstantes", 2))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.color").exists());
        // Sin forma
        enviar(post("/api/bibliotecas"), Map.of("nombre", "Sin forma " + sfx))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.cantidadEstantes").value("Indicá cuántos estantes tiene"));

        // Un estante de otro mueble no se puede «adoptar»
        JsonNode a = leer(enviar(post("/api/bibliotecas"), Map.of("nombre", "A " + sfx, "cantidadEstantes", 1)));
        JsonNode b = leer(enviar(post("/api/bibliotecas"), Map.of("nombre", "B " + sfx, "cantidadEstantes", 1)));
        enviar(put("/api/bibliotecas/" + b.get("idBiblioteca").asLong()), Map.of("nombre", "B " + sfx, "estantes", List.of(
                estante(a.at("/estantes/0/idUbicacion").asLong(), 0, 0, 2, 1, null, null))))
                .andExpect(status().isBadRequest());
        // Los márgenes vacíos se recortan
        JsonNode corrida = leer(enviar(put("/api/bibliotecas/" + a.get("idBiblioteca").asLong()), Map.of("nombre", "A " + sfx, "estantes", List.of(
                estante(a.at("/estantes/0/idUbicacion").asLong(), 3, 5, 2, 1, null, null))))
                .andExpect(status().isOk()));
        assertThat(corrida.at("/estantes/0/columna").asInt()).isZero();
        assertThat(corrida.at("/estantes/0/fila").asInt()).isZero();
    }

    @Test
    void elHistorialGuardaComoSeLlamabaElEstante() throws Exception {
        JsonNode b = leer(enviar(post("/api/bibliotecas"), Map.of("nombre", "Escalera " + sfx, "estantes", List.of(
                estante(null, 0, 0, 3, 1, null, null),
                estante(null, 1, 1, 2, 1, "Arriba", null)))));
        long abajo = b.at("/estantes/0/idUbicacion").asLong();
        long arriba = b.at("/estantes/1/idUbicacion").asLong();
        long libro = crearLibro("Escalado " + sfx, abajo);
        mvc.perform(patch("/api/libros/" + libro + "/ubicacion").header(PERFIL, perfil).contentType(MediaType.APPLICATION_JSON)
                .content("{\"ubicacionId\":" + arriba + "}")).andExpect(status().isOk());

        // Renombrar el estante después no cambia lo que dice el evento
        enviar(put("/api/bibliotecas/" + b.get("idBiblioteca").asLong()), Map.of("nombre", "Escalera " + sfx, "estantes", List.of(
                estante(abajo, 0, 0, 3, 1, null, null),
                estante(arriba, 1, 1, 2, 1, "Cima", null)))).andExpect(status().isOk());
        JsonNode movido = leer(mvc.perform(get("/api/libros/" + libro + "/eventos"))).get(0);
        assertThat(movido.get("tipo").asText()).isEqualTo("MOVIDO");
        assertThat(movido.at("/origen/etiqueta").asText()).isEqualTo("Estante 1");
        assertThat(movido.at("/destino/etiqueta").asText()).isEqualTo("Arriba");
    }

    // ── Helpers ──────────────────────────────────────────────────────────────

    private static Map<String, Object> estante(Long id, int columna, int fila, int ancho, int alto, String nombre, String color) {
        Map<String, Object> e = new HashMap<>();
        e.put("idUbicacion", id);
        e.put("columna", columna);
        e.put("fila", fila);
        e.put("ancho", ancho);
        e.put("alto", alto);
        e.put("nombre", nombre);
        e.put("color", color);
        return e;
    }

    private long crearLibro(String titulo, long ubicacionId) throws Exception {
        Map<String, Object> body = Map.of(
                "titulo", titulo, "paginas", 100, "ubicacionId", ubicacionId,
                "autores", List.of(Map.of("nombre", "Autora " + sfx, "sexo", "F", "paisNombre", "Argentina")),
                "generos", List.of(Map.of("descripcion", "Novela")),
                "editoriales", List.of(Map.of("nombre", "Editorial " + sfx, "paisNombre", "Argentina")));
        return leer(enviar(post("/api/libros"), body).andExpect(status().isCreated())).get("idLibro").asLong();
    }

    private ResultActions enviar(MockHttpServletRequestBuilder req, Object body) throws Exception {
        return mvc.perform(req.header(PERFIL, perfil).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)));
    }

    private JsonNode leer(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString());
    }
}
