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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.MiBiblioteca.biblioteca.service.PerfilesInicializador;
import com.MiBiblioteca.biblioteca.support.IntegrationTestBase;
import com.fasterxml.jackson.databind.JsonNode;

/**
 * Perfiles de la casa, libros fuera del estante y actividad compartida, contra
 * un MySQL real. Los nombres llevan un sufijo porque la base se comparte entre
 * clases de test.
 */
class FamiliaIntegrationTest extends IntegrationTestBase {

    @Autowired PerfilesInicializador inicializador;

    private String sfx;
    private long ramiro, luli, alejandro, teresa;
    private long idBiblioteca;
    private String nombreBiblioteca;
    /** idUbicacion por número de estante (1..5). */
    private final Map<Integer, Long> estante = new HashMap<>();

    @BeforeEach
    void prepararCasa() throws Exception {
        sfx = UUID.randomUUID().toString().substring(0, 6);
        ramiro = crearPerfil("Ramiro " + sfx);
        luli = crearPerfil("Luli " + sfx);
        alejandro = crearPerfil("Alejandro " + sfx);
        teresa = crearPerfil("Teresa " + sfx);
        nombreBiblioteca = "Living " + sfx;
        JsonNode bib = leer(como(ramiro, post("/api/bibliotecas"), Map.of("nombre", nombreBiblioteca, "cantidadEstantes", 5))
                .andExpect(status().isCreated()));
        idBiblioteca = bib.get("idBiblioteca").asLong();
        bib.get("estantes").forEach(e -> estante.put(e.get("estante").asInt(), e.get("idUbicacion").asLong()));
    }

    @Test
    void recorridoCompleto_moverSacarBuscarYDevolver() throws Exception {
        long id = crearLibro(ramiro, "Rayuela " + sfx, 2);

        // Ramiro lo mueve del estante 2 al 4
        JsonNode movido = leer(como(ramiro, patch("/api/libros/" + id + "/ubicacion"), Map.of("ubicacionId", estante.get(4)))
                .andExpect(status().isOk()));
        assertThat(movido.at("/ubicacion/estante").asInt()).isEqualTo(4);
        assertThat(movido.get("estado").asText()).isEqualTo("EN_ESTANTE");

        // Luli lo saca para leerlo
        JsonNode leyendo = leer(como(luli, post("/api/libros/" + id + "/salida"), Map.of("modo", "LEYENDO", "clientRequestId", clave()))
                .andExpect(status().isOk()));
        assertThat(leyendo.get("estado").asText()).isEqualTo("LEYENDO");
        assertThat(leyendo.at("/tenedor/nombre").asText()).isEqualTo("Luli " + sfx);
        assertThat(leyendo.get("fueraDesde").isNull()).isFalse();
        // El estante habitual se conserva
        assertThat(leyendo.at("/ubicacion/estante").asInt()).isEqualTo(4);

        // Los conteos reflejan la salida: el estante 4 queda sin libros presentes y con uno afuera
        JsonNode est4 = estanteDeBiblioteca(4);
        assertThat(est4.get("cantidadLibros").asLong()).isZero();
        assertThat(est4.get("cantidadFuera").asLong()).isEqualTo(1);

        // Alejandro lo busca: ve quién lo tiene y dónde va
        JsonNode encontrado = buscarEnCatalogo("Rayuela " + sfx);
        assertThat(encontrado.get("estado").asText()).isEqualTo("LEYENDO");
        assertThat(encontrado.at("/tenedor/idUsuario").asLong()).isEqualTo(luli);
        assertThat(encontrado.at("/ubicacion/biblioteca").asText()).isEqualTo(nombreBiblioteca);
        assertThat(encontrado.at("/ubicacion/estante").asInt()).isEqualTo(4);

        // …y los dos eventos (además del alta), del más reciente al más viejo
        JsonNode eventos = leer(mvc.perform(get("/api/libros/" + id + "/eventos")).andExpect(status().isOk()));
        assertThat(eventos).hasSize(3);
        assertThat(eventos.get(0).get("tipo").asText()).isEqualTo("LEYENDO");
        assertThat(eventos.get(0).at("/actor/nombre").asText()).isEqualTo("Luli " + sfx);
        assertThat(eventos.get(0).at("/tenedor/nombre").asText()).isEqualTo("Luli " + sfx);
        assertThat(eventos.get(0).at("/origen/estante").asInt()).isEqualTo(4);
        assertThat(eventos.get(1).get("tipo").asText()).isEqualTo("MOVIDO");
        assertThat(eventos.get(1).at("/actor/nombre").asText()).isEqualTo("Ramiro " + sfx);
        assertThat(eventos.get(1).at("/origen/estante").asInt()).isEqualTo(2);
        assertThat(eventos.get(1).at("/destino/estante").asInt()).isEqualTo(4);
        assertThat(eventos.get(1).at("/destino/biblioteca").asText()).isEqualTo(nombreBiblioteca);
        assertThat(eventos.get(2).get("tipo").asText()).isEqualTo("AGREGADO");

        // Alejandro no puede sacarlo ni moverlo mientras lo tiene Luli
        como(alejandro, post("/api/libros/" + id + "/salida"), Map.of("modo", "LEYENDO"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("«Rayuela " + sfx + "» ya no está en el estante. Lo está leyendo Luli " + sfx + "."));
        como(alejandro, patch("/api/libros/" + id + "/ubicacion"), Map.of("ubicacionId", estante.get(1)))
                .andExpect(status().isConflict());

        // Teresa lo devuelve a su estante habitual
        JsonNode devuelto = leer(como(teresa, post("/api/libros/" + id + "/devolucion"), Map.of("clientRequestId", clave()))
                .andExpect(status().isOk()));
        assertThat(devuelto.get("estado").asText()).isEqualTo("EN_ESTANTE");
        assertThat(devuelto.get("tenedor").isNull()).isTrue();
        assertThat(devuelto.at("/ubicacion/estante").asInt()).isEqualTo(4);
        assertThat(estanteDeBiblioteca(4).get("cantidadLibros").asLong()).isEqualTo(1);
        assertThat(estanteDeBiblioteca(4).get("cantidadFuera").asLong()).isZero();

        JsonNode devolucion = leer(mvc.perform(get("/api/libros/" + id + "/eventos"))).get(0);
        assertThat(devolucion.get("tipo").asText()).isEqualTo("DEVUELTO");
        assertThat(devolucion.at("/actor/nombre").asText()).isEqualTo("Teresa " + sfx);
        assertThat(devolucion.at("/tenedor/nombre").asText()).isEqualTo("Luli " + sfx);
        assertThat(devolucion.at("/destino/estante").asInt()).isEqualTo(4);
        assertThat(devolucion.get("origen").isNull()).isTrue(); // volvió a su estante habitual

        // Otra devolución (otro dispositivo con datos viejos): conflicto que dice dónde quedó
        como(alejandro, post("/api/libros/" + id + "/devolucion"), Map.of())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("«Rayuela " + sfx + "» ya está en su estante: "
                        + nombreBiblioteca + " · Estante 4. Lo devolvió Teresa " + sfx + "."));

        // La actividad de la casa muestra todo, del más reciente al más viejo
        JsonNode actividad = leer(mvc.perform(get("/api/actividad?limite=200")).andExpect(status().isOk()));
        List<String> tipos = new ArrayList<>();
        actividad.forEach(e -> { if (e.get("idLibro").asLong() == id) tipos.add(e.get("tipo").asText()); });
        assertThat(tipos).containsExactly("DEVUELTO", "LEYENDO", "MOVIDO", "AGREGADO");
    }

    @Test
    void fueraDelEstanteConOtroResponsableYDevolucionAOtroEstante() throws Exception {
        long id = crearLibro(ramiro, "Ficciones " + sfx, 1);

        // Luli registra que se lo llevó Alejandro, sin empezar a leerlo
        JsonNode fuera = leer(como(luli, post("/api/libros/" + id + "/salida"), Map.of("modo", "FUERA", "tenedorId", alejandro))
                .andExpect(status().isOk()));
        assertThat(fuera.get("estado").asText()).isEqualTo("FUERA");
        assertThat(fuera.at("/tenedor/idUsuario").asLong()).isEqualTo(alejandro);
        JsonNode evento = leer(mvc.perform(get("/api/libros/" + id + "/eventos"))).get(0);
        assertThat(evento.get("tipo").asText()).isEqualTo("FUERA");
        assertThat(evento.at("/actor/idUsuario").asLong()).isEqualTo(luli);       // quién lo registró
        assertThat(evento.at("/tenedor/idUsuario").asLong()).isEqualTo(alejandro); // quién lo tiene

        // Alejandro empieza a leerlo: mismo tenedor, cambia el estado
        JsonNode leyendo = leer(como(alejandro, post("/api/libros/" + id + "/salida"), Map.of("modo", "LEYENDO")).andExpect(status().isOk()));
        assertThat(leyendo.get("estado").asText()).isEqualTo("LEYENDO");

        // Editar con el libro afuera no puede cambiar su estante: eso se hace al devolverlo
        Map<String, Object> edicion = edicion(leyendo, estante.get(5));
        como(ramiro, put("/api/libros/" + id), edicion)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.ubicacionId").value(
                        "Lo está leyendo Alejandro " + sfx + ". Para cambiarlo de estante, registrá la devolución eligiendo el estante nuevo."));
        // …pero sí sus datos, sin tocar la salida
        JsonNode editado = leer(como(ramiro, put("/api/libros/" + id), edicion(leyendo, estante.get(1))).andExpect(status().isOk()));
        assertThat(editado.get("estado").asText()).isEqualTo("LEYENDO");
        assertThat(editado.at("/tenedor/idUsuario").asLong()).isEqualTo(alejandro);

        // Lo devuelve en el estante 3: ese pasa a ser su estante habitual
        JsonNode devuelto = leer(como(teresa, post("/api/libros/" + id + "/devolucion"), Map.of("ubicacionId", estante.get(3)))
                .andExpect(status().isOk()));
        assertThat(devuelto.at("/ubicacion/idUbicacion").asLong()).isEqualTo(estante.get(3));
        JsonNode devolucion = leer(mvc.perform(get("/api/libros/" + id + "/eventos"))).get(0);
        assertThat(devolucion.at("/origen/estante").asInt()).isEqualTo(1);
        assertThat(devolucion.at("/destino/estante").asInt()).isEqualTo(3);
        assertThat(estanteDeBiblioteca(1).get("cantidadLibros").asLong()).isZero();
        assertThat(estanteDeBiblioteca(3).get("cantidadLibros").asLong()).isEqualTo(1);
    }

    @Test
    void dosSalidasSimultaneasDelMismoEjemplar_soloUnaGana() throws Exception {
        long id = crearLibro(ramiro, "Simultáneo " + sfx, 2);

        List<MockHttpServletResponse> respuestas = enParalelo(
                () -> como(luli, post("/api/libros/" + id + "/salida"), Map.of("modo", "LEYENDO", "clientRequestId", clave())).andReturn().getResponse(),
                () -> como(alejandro, post("/api/libros/" + id + "/salida"), Map.of("modo", "LEYENDO", "clientRequestId", clave())).andReturn().getResponse());

        assertThat(respuestas).extracting(MockHttpServletResponse::getStatus).containsExactlyInAnyOrder(200, 409);
        assertThat(contarEventos(id, "LEYENDO")).isEqualTo(1);
        JsonNode libro = leer(mvc.perform(get("/api/libros/" + id)));
        MockHttpServletResponse perdedora = respuestas.stream().filter(r -> r.getStatus() == 409).findFirst().orElseThrow();
        // El que perdió se entera de quién lo tiene
        assertThat(json.readTree(perdedora.getContentAsString()).get("message").asText())
                .contains("Lo está leyendo " + libro.at("/tenedor/nombre").asText());
    }

    @Test
    void dobleToqueOReintento_noDuplicaEventos() throws Exception {
        long id = crearLibro(ramiro, "Doble toque " + sfx, 2);
        String salida = clave();
        List<MockHttpServletResponse> respuestas = enParalelo(
                () -> como(luli, post("/api/libros/" + id + "/salida"), Map.of("modo", "LEYENDO", "clientRequestId", salida)).andReturn().getResponse(),
                () -> como(luli, post("/api/libros/" + id + "/salida"), Map.of("modo", "LEYENDO", "clientRequestId", salida)).andReturn().getResponse());
        assertThat(respuestas).extracting(MockHttpServletResponse::getStatus).containsOnly(200);
        // Reintento secuencial
        como(luli, post("/api/libros/" + id + "/salida"), Map.of("modo", "LEYENDO", "clientRequestId", salida)).andExpect(status().isOk());
        assertThat(contarEventos(id, "LEYENDO")).isEqualTo(1);

        String devolucion = clave();
        como(teresa, post("/api/libros/" + id + "/devolucion"), Map.of("clientRequestId", devolucion)).andExpect(status().isOk());
        // El reintento de la misma devolución responde bien (sin 409 ni otro evento)
        como(teresa, post("/api/libros/" + id + "/devolucion"), Map.of("clientRequestId", devolucion))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("EN_ESTANTE"));
        assertThat(contarEventos(id, "DEVUELTO")).isEqualTo(1);

        String mover = clave();
        como(ramiro, patch("/api/libros/" + id + "/ubicacion"), Map.of("ubicacionId", estante.get(5), "clientRequestId", mover)).andExpect(status().isOk());
        como(ramiro, patch("/api/libros/" + id + "/ubicacion"), Map.of("ubicacionId", estante.get(5), "clientRequestId", mover)).andExpect(status().isOk());
        assertThat(contarEventos(id, "MOVIDO")).isEqualTo(1);
    }

    @Test
    void elPerfilActivoSeValidaEnElServidor() throws Exception {
        long id = crearLibro(ramiro, "Sin perfil " + sfx, 2);
        String body = json.writeValueAsString(Map.of("modo", "LEYENDO"));

        mvc.perform(post("/api/libros/" + id + "/salida").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PERFIL_REQUERIDO"));
        mvc.perform(post("/api/libros/" + id + "/salida").header(PERFIL, 987_654).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PERFIL_INEXISTENTE"));
        // Altas, ediciones, mudanzas y bajas también registran quién las hizo
        mvc.perform(post("/api/libros").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(libro("X", 2))))
                .andExpect(jsonPath("$.code").value("PERFIL_REQUERIDO"));
        mvc.perform(delete("/api/libros/" + id)).andExpect(jsonPath("$.code").value("PERFIL_REQUERIDO"));
        assertThat(contarEventos(id, "LEYENDO")).isZero();
        assertThat(leer(mvc.perform(get("/api/libros/" + id))).get("estado").asText()).isEqualTo("EN_ESTANTE");

        // Sin alta pública de perfiles
        mvc.perform(post("/api/usuarios").contentType(MediaType.APPLICATION_JSON).content("{\"nombre\":\"Intrusa\"}"))
                .andExpect(status().isMethodNotAllowed());
        // Un perfil que ya no existe es 404 en /api/perfiles/{id} (el frontend vuelve al selector)
        mvc.perform(get("/api/perfiles/987654")).andExpect(status().isNotFound());
        mvc.perform(get("/api/perfiles/" + luli)).andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Luli " + sfx));
    }

    @Test
    void unaEdicionConDatosViejosNoDeshaceUnaDevolucionNiUnaMudanza() throws Exception {
        long id = crearLibro(ramiro, "Edición vieja " + sfx, 2);
        // Ramiro abre la edición acá (versión y estante 2)…
        JsonNode abierto = leer(mvc.perform(get("/api/libros/" + id)));

        // …mientras tanto Luli lo saca y Teresa lo devuelve en el estante 4
        como(luli, post("/api/libros/" + id + "/salida"), Map.of("modo", "LEYENDO")).andExpect(status().isOk());
        como(teresa, post("/api/libros/" + id + "/devolucion"), Map.of("ubicacionId", estante.get(4))).andExpect(status().isOk());

        // Guardar el formulario viejo (con el estante 2) se rechaza y no lo vuelve a mover
        como(ramiro, put("/api/libros/" + id), edicion(abierto, estante.get(2)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Mientras editabas, alguien cambió dónde está «Edición vieja " + sfx
                        + "»: ahora está en " + nombreBiblioteca + " · Estante 4. Revisá la ubicación y volvé a guardar."));
        assertThat(leer(mvc.perform(get("/api/libros/" + id))).at("/ubicacion/estante").asInt()).isEqualTo(4);

        // Con los datos actualizados, la edición que cambia el estante sí pasa y deja el mismo evento que una mudanza
        JsonNode actual = leer(mvc.perform(get("/api/libros/" + id)));
        JsonNode editado = leer(como(ramiro, put("/api/libros/" + id), edicion(actual, estante.get(5))).andExpect(status().isOk()));
        assertThat(editado.at("/ubicacion/estante").asInt()).isEqualTo(5);
        assertThat(editado.get("version").asLong()).isGreaterThan(actual.get("version").asLong());
        JsonNode mudanza = leer(mvc.perform(get("/api/libros/" + id + "/eventos"))).get(0);
        assertThat(mudanza.get("tipo").asText()).isEqualTo("MOVIDO");
        assertThat(mudanza.at("/actor/idUsuario").asLong()).isEqualTo(ramiro);
        assertThat(mudanza.at("/origen/estante").asInt()).isEqualTo(4);
        assertThat(mudanza.at("/destino/estante").asInt()).isEqualTo(5);

        // Una edición sin cambio de ubicación con datos viejos no se rechaza (no pisa nada del estado físico)
        como(ramiro, put("/api/libros/" + id), edicion(actual, estante.get(5))).andExpect(status().isOk());
    }

    @Test
    void bibliotecasNoPierdenElEstanteHabitualDeUnLibroAfuera() throws Exception {
        long id = crearLibro(ramiro, "Afuera " + sfx, 5);
        como(luli, post("/api/libros/" + id + "/salida"), Map.of("modo", "LEYENDO")).andExpect(status().isOk());

        // El estante 5 está vacío a la vista, pero es el lugar al que vuelve el libro
        mvc.perform(put("/api/bibliotecas/" + idBiblioteca).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("nombre", nombreBiblioteca, "cantidadEstantes", 4))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("El estante 5 tiene libros. Movelos antes de quitar estantes."
                        + " Uno está fuera del estante: cuando vuelva, devolvelo eligiendo otro estante."));
        mvc.perform(delete("/api/bibliotecas/" + idBiblioteca)).andExpect(status().isConflict());

        JsonNode bib = biblioteca();
        assertThat(bib.get("cantidadLibros").asLong()).isZero();
        assertThat(bib.get("cantidadFuera").asLong()).isEqualTo(1);

        // Renombrar la biblioteca no cambia lo que dicen los eventos
        mvc.perform(put("/api/bibliotecas/" + idBiblioteca).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("nombre", "Estudio " + sfx, "cantidadEstantes", 5))))
                .andExpect(status().isOk());
        JsonNode salida = leer(mvc.perform(get("/api/libros/" + id + "/eventos"))).get(0);
        assertThat(salida.at("/origen/biblioteca").asText()).isEqualTo(nombreBiblioteca);
        // El libro sí muestra el nombre nuevo de su estante habitual
        assertThat(leer(mvc.perform(get("/api/libros/" + id))).at("/ubicacion/biblioteca").asText()).isEqualTo("Estudio " + sfx);

        // Devuelto a otra biblioteca, la vieja se puede borrar y los eventos conservan los nombres
        JsonNode otra = leer(como(ramiro, post("/api/bibliotecas"), Map.of("nombre", "Pasillo " + sfx, "cantidadEstantes", 1)));
        como(luli, post("/api/libros/" + id + "/devolucion"), Map.of("ubicacionId", otra.at("/estantes/0/idUbicacion").asLong()))
                .andExpect(status().isOk());
        mvc.perform(delete("/api/bibliotecas/" + idBiblioteca)).andExpect(status().isNoContent());
        JsonNode eventos = leer(mvc.perform(get("/api/libros/" + id + "/eventos")));
        assertThat(eventos.get(0).at("/origen/biblioteca").asText()).isEqualTo("Estudio " + sfx);
        assertThat(eventos.get(0).at("/origen/idUbicacion").isNull()).isTrue(); // el estante ya no existe
        assertThat(eventos.get(0).at("/destino/biblioteca").asText()).isEqualTo("Pasillo " + sfx);
    }

    @Test
    void borrarUnLibroConservaSuHistorialEnLaActividad() throws Exception {
        long id = crearLibro(ramiro, "Para borrar " + sfx, 1);
        como(luli, post("/api/libros/" + id + "/salida"), Map.of("modo", "LEYENDO")).andExpect(status().isOk());
        mvc.perform(delete("/api/libros/" + id).header(PERFIL, teresa)).andExpect(status().isNoContent());

        mvc.perform(get("/api/libros/" + id + "/eventos")).andExpect(status().isNotFound());
        JsonNode actividad = leer(mvc.perform(get("/api/actividad")));
        List<JsonNode> delLibro = new ArrayList<>();
        actividad.forEach(e -> { if (e.get("libroTitulo").asText().equals("Para borrar " + sfx)) delLibro.add(e); });
        assertThat(delLibro).extracting(e -> e.get("tipo").asText()).containsExactly("ELIMINADO", "LEYENDO", "AGREGADO");
        assertThat(delLibro).allMatch(e -> e.get("idLibro").isNull());
        assertThat(delLibro.get(0).at("/actor/nombre").asText()).isEqualTo("Teresa " + sfx);
        assertThat(delLibro.get(0).at("/tenedor/nombre").asText()).isEqualTo("Luli " + sfx);
    }

    @Test
    void laConfiguracionDePerfilesSePuedeRepetirSinPerderNada() throws Exception {
        List<String> nombres = List.of("Ana " + sfx, "Bruno " + sfx, "Carla " + sfx, "Dario " + sfx);
        PerfilesInicializador.Resultado primera = inicializador.sincronizar(nombres);
        assertThat(primera.creados()).isEqualTo(4);
        Map<String, Long> ids = idsPorNombre();

        // Datos de Ana que no se pueden perder
        long id = crearLibro(ramiro, "Leído por Ana " + sfx, 1);
        long ana = ids.get("Ana " + sfx);
        mvc.perform(post("/api/usuarios/" + ana + "/leidos/" + id)).andExpect(status().isOk());
        mvc.perform(post("/api/deseados/" + ana).contentType(MediaType.APPLICATION_JSON).content("{\"titulo\":\"Deseo " + sfx + "\"}"))
                .andExpect(status().isOk());
        como(ana, post("/api/libros/" + id + "/salida"), Map.of("modo", "LEYENDO")).andExpect(status().isOk());

        // Repetir (con espacios, mayúsculas, acentos y repetidos) no crea ni borra a nadie
        PerfilesInicializador.Resultado segunda = inicializador.sincronizar(
                List.of("  ána " + sfx.toUpperCase(), "Bruno " + sfx, "", "BRUNO " + sfx, "Carla " + sfx, "Dario " + sfx));
        assertThat(segunda.creados()).isZero();
        assertThat(idsPorNombre()).containsAllEntriesOf(ids);
        assertThat(jdbc.queryForObject("select count(*) from usuario where nombre = ?", Long.class, "Ana " + sfx)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from usuario_libro_leido where id_usuario = ?", Long.class, ana)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from deseado where id_usuario = ?", Long.class, ana)).isEqualTo(1);
        assertThat(contarEventos(id, "LEYENDO")).isEqualTo(1);

        // Agregar un nombre suma un perfil; sacar uno de la lista no lo borra
        PerfilesInicializador.Resultado tercera = inicializador.sincronizar(List.of("Ana " + sfx, "Bruno " + sfx, "Elena " + sfx));
        assertThat(tercera.creados()).isEqualTo(1);
        assertThat(idsPorNombre()).containsKeys("Carla " + sfx, "Dario " + sfx, "Elena " + sfx);

        // El selector los lista en el orden de la configuración, con avatares distintos
        JsonNode perfiles = leer(mvc.perform(get("/api/perfiles")).andExpect(status().isOk()));
        List<String> orden = new ArrayList<>();
        List<String> avatares = new ArrayList<>();
        perfiles.forEach(p -> {
            if (p.get("nombre").asText().matches("(Ana|Bruno|Elena) " + sfx)) {
                orden.add(p.get("nombre").asText());
                avatares.add(p.get("avatar").asText());
            }
        });
        assertThat(orden).containsExactly("Ana " + sfx, "Bruno " + sfx, "Elena " + sfx);
        assertThat(avatares).doesNotHaveDuplicates().doesNotContainNull();
        assertThat(perfiles.get(0).has("librosLeidos")).isFalse(); // sin datos personales
    }

    // ── Helpers ──────────────────────────────────────────────────────────────

    private ResultActions como(long perfil, MockHttpServletRequestBuilder req, Object body) throws Exception {
        return mvc.perform(req.header(PERFIL, perfil).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)));
    }

    private long crearLibro(long perfil, String titulo, int numeroEstante) throws Exception {
        return leer(como(perfil, post("/api/libros"), libro(titulo, numeroEstante)).andExpect(status().isCreated()))
                .get("idLibro").asLong();
    }

    private Map<String, Object> libro(String titulo, int numeroEstante) {
        Map<String, Object> m = new HashMap<>();
        m.put("titulo", titulo);
        m.put("paginas", 300);
        m.put("ubicacionId", estante.get(numeroEstante));
        m.put("autores", List.of(Map.of("nombre", "Julio Cortázar", "sexo", "M", "paisNombre", "Argentina")));
        m.put("generos", List.of(Map.of("descripcion", "Novela")));
        m.put("editoriales", List.of(Map.of("nombre", "Sudamericana", "paisNombre", "Argentina")));
        return m;
    }

    /** El PUT que manda el formulario de edición a partir de un libro leído de la API. */
    private static Map<String, Object> edicion(JsonNode libro, long ubicacionId) {
        Map<String, Object> m = new HashMap<>();
        m.put("titulo", libro.get("titulo").asText());
        m.put("paginas", libro.get("paginas").asInt());
        m.put("ubicacionId", ubicacionId);
        m.put("version", libro.get("version").asLong());
        m.put("autores", List.of(Map.of("idAutor", libro.at("/autores/0/idAutor").asLong())));
        m.put("generos", List.of(Map.of("idGenero", libro.at("/generos/0/idGenero").asLong())));
        m.put("editoriales", List.of(Map.of("idEditorial", libro.at("/editoriales/0/idEditorial").asLong())));
        return m;
    }

    private JsonNode buscarEnCatalogo(String titulo) throws Exception {
        for (JsonNode l : leer(mvc.perform(get("/api/libros")))) if (l.get("titulo").asText().equals(titulo)) return l;
        throw new AssertionError("No está en el catálogo: " + titulo);
    }

    private JsonNode biblioteca() throws Exception {
        for (JsonNode b : leer(mvc.perform(get("/api/bibliotecas")))) if (b.get("idBiblioteca").asLong() == idBiblioteca) return b;
        throw new AssertionError("No existe la biblioteca");
    }

    private JsonNode estanteDeBiblioteca(int numero) throws Exception {
        for (JsonNode e : biblioteca().get("estantes")) if (e.get("estante").asInt() == numero) return e;
        throw new AssertionError("No existe el estante " + numero);
    }

    private long contarEventos(long idLibro, String tipo) {
        return jdbc.queryForObject("select count(*) from evento_libro where id_libro = ? and tipo = ?", Long.class, idLibro, tipo);
    }

    private Map<String, Long> idsPorNombre() {
        Map<String, Long> ids = new HashMap<>();
        jdbc.query("select id_usuario, nombre from usuario where nombre like ?",
                rs -> { ids.put(rs.getString("nombre"), rs.getLong("id_usuario")); }, "% " + sfx);
        return ids;
    }

    /** Lanza las dos llamadas a la vez (después de una largada común). */
    @SafeVarargs
    private List<MockHttpServletResponse> enParalelo(Callable<MockHttpServletResponse>... llamadas) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(llamadas.length);
        CountDownLatch largada = new CountDownLatch(1);
        List<Future<MockHttpServletResponse>> futuros = new ArrayList<>();
        for (Callable<MockHttpServletResponse> c : llamadas) {
            futuros.add(pool.submit(() -> {
                largada.await();
                return c.call();
            }));
        }
        largada.countDown();
        List<MockHttpServletResponse> respuestas = new ArrayList<>();
        for (Future<MockHttpServletResponse> f : futuros) respuestas.add(f.get());
        pool.shutdown();
        return respuestas;
    }

    private static String clave() {
        return UUID.randomUUID().toString();
    }

    private JsonNode leer(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString());
    }
}
