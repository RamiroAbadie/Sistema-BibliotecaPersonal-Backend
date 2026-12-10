package com.MiBiblioteca.biblioteca.service.foto;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.util.unit.DataSize;

import com.MiBiblioteca.biblioteca.config.FotoProperties;
import com.MiBiblioteca.biblioteca.config.OpenAiProperties;
import com.MiBiblioteca.biblioteca.exceptions.AnalisisFotoException;
import com.MiBiblioteca.biblioteca.repository.AutorRepository;
import com.MiBiblioteca.biblioteca.repository.EditorialRepository;
import com.MiBiblioteca.biblioteca.repository.GeneroRepository;
import com.MiBiblioteca.biblioteca.repository.PaisRepository;

class AnalisisFotoServiceTest {

    @Test
    void sinClaveDevuelveErrorRecuperableSinLlamarAOpenAi() {
        OpenAiLibroExtractor extractor = mock(OpenAiLibroExtractor.class);
        AnalisisFotoService service = new AnalisisFotoService(
                new OpenAiProperties("", "modelo", "http://x", "high", Duration.ofSeconds(5), true, 6),
                new FotoProperties(DataSize.ofMegabytes(8), 10, 4, Duration.ofSeconds(15)), extractor,
                mock(AutorRepository.class), mock(EditorialRepository.class), mock(GeneroRepository.class),
                mock(PaisRepository.class), mock(HistorialAnalisisFoto.class));

        assertThatThrownBy(() -> service.analizar(new MockMultipartFile("foto", new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF}), false))
                .isInstanceOf(AnalisisFotoException.class)
                .extracting("code").isEqualTo("IA_NO_CONFIGURADA");
        verifyNoInteractions(extractor);
    }

    @Test
    void toStringNoExponeLaClave() {
        String texto = new OpenAiProperties("sk-secreta", "m", "u", "high", Duration.ofSeconds(1), true, 6).toString();
        org.assertj.core.api.Assertions.assertThat(texto).doesNotContain("sk-secreta");
    }
}
