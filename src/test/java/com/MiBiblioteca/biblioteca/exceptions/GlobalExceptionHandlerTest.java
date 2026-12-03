package com.MiBiblioteca.biblioteca.exceptions;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.MiBiblioteca.biblioteca.controllers.LibroController;
import com.MiBiblioteca.biblioteca.service.foto.AnalisisFotoService;
import com.MiBiblioteca.biblioteca.service.interfaces.EventoLibroService;
import com.MiBiblioteca.biblioteca.service.interfaces.LibroService;

/** Un error interno NO se disfraza de 404 (antes cualquier RuntimeException era 404). */
@WebMvcTest(LibroController.class)
class GlobalExceptionHandlerTest {

    @Autowired MockMvc mvc;
    @MockitoBean LibroService libroService;
    @MockitoBean AnalisisFotoService analisisFotoService;
    @MockitoBean EventoLibroService eventoLibroService;

    @Test
    void recursoInexistenteEs404() throws Exception {
        when(libroService.getLibroById(1L)).thenThrow(new NotFoundException("Libro no encontrado"));
        mvc.perform(get("/api/libros/1"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NO_ENCONTRADO"));
    }

    @Test
    void errorInternoEs500ConMensajeGenerico() throws Exception {
        when(libroService.getLibroById(2L)).thenThrow(new IllegalStateException("se cayó la base: detalle interno"));
        mvc.perform(get("/api/libros/2"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("ERROR_INTERNO"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("detalle interno"))));
    }

    @Test
    void metodoNoSoportadoMantieneSuStatus() throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch("/api/libros"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.status").value(405));
    }
}
