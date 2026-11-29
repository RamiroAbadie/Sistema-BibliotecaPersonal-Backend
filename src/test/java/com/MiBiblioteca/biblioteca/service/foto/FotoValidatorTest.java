package com.MiBiblioteca.biblioteca.service.foto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

import com.MiBiblioteca.biblioteca.exceptions.AnalisisFotoException;

class FotoValidatorTest {

    @Test
    void detectaFormatosPorContenido() {
        assertThat(FotoValidator.validar(new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0}, 100)).isEqualTo("image/jpeg");
        assertThat(FotoValidator.validar(new byte[]{(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 0}, 100)).isEqualTo("image/png");
        assertThat(FotoValidator.validar("RIFF0000WEBPVP8 ".getBytes(), 100)).isEqualTo("image/webp");
    }

    @Test
    void rechazaVacioGrandeYDesconocido() {
        assertThatThrownBy(() -> FotoValidator.validar(new byte[0], 100))
                .isInstanceOf(AnalisisFotoException.class).extracting("code").isEqualTo("FOTO_INVALIDA");
        assertThatThrownBy(() -> FotoValidator.validar(new byte[200], 100))
                .extracting("code").isEqualTo("FOTO_DEMASIADO_GRANDE");
        assertThatThrownBy(() -> FotoValidator.validar("GIF89a......".getBytes(), 100))
                .extracting("code").isEqualTo("FOTO_FORMATO_INVALIDO");
    }
}
