package com.MiBiblioteca.biblioteca.service.foto;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.MiBiblioteca.biblioteca.entity.dto.BorradorLibroResponse.Candidato;
import com.MiBiblioteca.biblioteca.entity.dto.BorradorLibroResponse.Coincidencia;

class CatalogoMatcherTest {

    record Item(Long id, String nombre) { }

    private static final List<Item> AUTORES = List.of(
            new Item(1L, "Gabriel García Márquez"),
            new Item(2L, "Jorge Luis Borges"),
            new Item(3L, "aaa"),
            new Item(4L, "aaa"),
            new Item(5L, "Gabriel Rolón"));

    private static Coincidencia buscar(String nombre, List<Item> catalogo, Set<String> relleno) {
        return CatalogoMatcher.coincidir(nombre, catalogo, Item::id, Item::nombre, relleno);
    }

    @Test
    void exactaIgnoraMayusculasAcentosYPuntuacion() {
        Coincidencia c = buscar("GABRIEL GARCIA MARQUEZ.", AUTORES, Set.of());
        assertThat(c.exacta()).isTrue();
        assertThat(c.candidatos()).first().extracting(Candidato::id).isEqualTo(1L);
    }

    @Test
    void inicialesSonCandidatoPeroNoExacta() {
        Coincidencia c = buscar("G. García Márquez", AUTORES, Set.of());
        assertThat(c.exacta()).isFalse();
        assertThat(c.candidatos()).extracting(Candidato::id).containsExactly(1L);
    }

    @Test
    void homonimosSonAmbiguos() {
        Coincidencia c = buscar("AAA", AUTORES, Set.of());
        assertThat(c.exacta()).isFalse();
        assertThat(c.candidatos()).extracting(Candidato::id).containsExactlyInAnyOrder(3L, 4L);
    }

    @Test
    void compartirSoloElNombreDePilaNoEsCoincidencia() {
        assertThat(buscar("Gabriel Mistral", AUTORES, Set.of()).candidatos()).isEmpty();
    }

    @Test
    void erroresDeTipeoSeDetectan() {
        assertThat(buscar("Jorge Luis Borjes", AUTORES, Set.of()).candidatos())
                .extracting(Candidato::id).containsExactly(2L);
    }

    @Test
    void editorialesIgnoranPalabrasDeRelleno() {
        List<Item> eds = List.of(new Item(1L, "Planeta"), new Item(2L, "Sudamericana"), new Item(3L, "Ediciones de la flor"));
        Coincidencia planeta = buscar("Editorial Planeta", eds, CatalogoMatcher.RELLENO_EDITORIAL);
        assertThat(planeta.candidatos()).extracting(Candidato::id).containsExactly(1L);
        assertThat(planeta.exacta()).isFalse();
        assertThat(buscar("De la Flor", eds, CatalogoMatcher.RELLENO_EDITORIAL).candidatos())
                .extracting(Candidato::id).containsExactly(3L);
    }
}
