package com.MiBiblioteca.biblioteca.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.MiBiblioteca.biblioteca.entity.Editorial;
import com.MiBiblioteca.biblioteca.entity.Pais;

class EstadisticasServiceImplTest {

    @Test
    void laInicialIgnoraAcentosYSignosDeAperturaPeroRespetaLaEnie() {
        assertThat(EstadisticasServiceImpl.inicial("¿Quién mató a Palomino Molero?")).isEqualTo("Q");
        assertThat(EstadisticasServiceImpl.inicial("«El Aleph»")).isEqualTo("E");
        assertThat(EstadisticasServiceImpl.inicial("Ángeles y demonios")).isEqualTo("A");
        assertThat(EstadisticasServiceImpl.inicial("élite")).isEqualTo("E");
        assertThat(EstadisticasServiceImpl.inicial("Ñandú")).isEqualTo("Ñ");
        assertThat(EstadisticasServiceImpl.inicial("ñoquis")).isEqualTo("Ñ");
        assertThat(EstadisticasServiceImpl.inicial("  rayuela")).isEqualTo("R");
        assertThat(EstadisticasServiceImpl.inicial("1984")).isEqualTo("#");
        assertThat(EstadisticasServiceImpl.inicial("Ωmega")).isEqualTo("#");
        assertThat(EstadisticasServiceImpl.inicial("¡¿…?!")).isEqualTo("#");
        assertThat(EstadisticasServiceImpl.inicial(null)).isEqualTo("#");
    }

    @Test
    void elRellenoDeLosDatosViejosNoCuentaComoPaisNiEditorial() {
        assertThat(EstadisticasServiceImpl.esPaisDesconocido(pais("-"))).isTrue();
        assertThat(EstadisticasServiceImpl.esPaisDesconocido(pais(" "))).isTrue();
        assertThat(EstadisticasServiceImpl.esPaisDesconocido(null)).isTrue();
        assertThat(EstadisticasServiceImpl.esPaisDesconocido(pais("Argentina"))).isFalse();
        assertThat(EstadisticasServiceImpl.esEditorialDeRelleno(editorial("Sin editorial"))).isTrue();
        assertThat(EstadisticasServiceImpl.esEditorialDeRelleno(editorial("SIN  EDITORIAL."))).isTrue();
        assertThat(EstadisticasServiceImpl.esEditorialDeRelleno(editorial("Sudamericana"))).isFalse();
    }

    private static Pais pais(String nombre) {
        Pais p = new Pais();
        p.setNombre(nombre);
        return p;
    }

    private static Editorial editorial(String nombre) {
        Editorial e = new Editorial();
        e.setNombre(nombre);
        return e;
    }
}
