package com.MiBiblioteca.biblioteca.service.foto;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.MiBiblioteca.biblioteca.config.FotoProperties;
import com.MiBiblioteca.biblioteca.config.OpenAiProperties;
import com.MiBiblioteca.biblioteca.entity.Autor;
import com.MiBiblioteca.biblioteca.entity.Editorial;
import com.MiBiblioteca.biblioteca.entity.Genero;
import com.MiBiblioteca.biblioteca.entity.dto.BorradorLibroResponse;
import com.MiBiblioteca.biblioteca.entity.dto.BorradorLibroResponse.Coincidencia;
import com.MiBiblioteca.biblioteca.exceptions.AnalisisFotoException;
import com.MiBiblioteca.biblioteca.repository.AutorRepository;
import com.MiBiblioteca.biblioteca.repository.EditorialRepository;
import com.MiBiblioteca.biblioteca.repository.GeneroRepository;
import com.MiBiblioteca.biblioteca.service.foto.OpenAiLibroExtractor.DatosFoto;

import lombok.RequiredArgsConstructor;

/**
 * Convierte una foto en un borrador de libro. Solo LEE la base (para
 * relacionar nombres con el catálogo): nunca crea ni modifica registros.
 * Sin @Transactional a propósito: no se retiene una conexión a la base
 * mientras se espera a OpenAI.
 */
@Service
@RequiredArgsConstructor
public class AnalisisFotoService {

    private final OpenAiProperties openAi;
    private final FotoProperties fotoProps;
    private final OpenAiLibroExtractor extractor;
    private final AutorRepository autorRepository;
    private final EditorialRepository editorialRepository;
    private final GeneroRepository generoRepository;

    public boolean disponible() {
        return openAi.configurado();
    }

    public BorradorLibroResponse analizar(MultipartFile foto) {
        if (!openAi.configurado()) {
            throw new AnalisisFotoException(HttpStatus.SERVICE_UNAVAILABLE, "IA_NO_CONFIGURADA",
                    "La carga por foto no está configurada en el servidor (faltan OPENAI_API_KEY u OPENAI_MODEL). "
                            + "Podés cargar el libro manualmente.");
        }
        byte[] bytes = leer(foto);
        String mime = FotoValidator.validar(bytes, fotoProps.maxSize().toBytes());

        List<Genero> generos = generoRepository.findAll();
        DatosFoto datos = extractor.extraer(bytes, mime, generos.stream().map(Genero::getDescripcion).sorted().toList());

        if (!datos.esLibro() && datos.titulo() == null && datos.autores().isEmpty()) {
            throw new AnalisisFotoException(HttpStatus.UNPROCESSABLE_ENTITY, "FOTO_SIN_LIBRO",
                    "No encontramos un libro en la foto. Probá con una foto de la tapa, el lomo o la página de créditos.");
        }

        List<Autor> autores = autorRepository.findAll();
        List<Editorial> editoriales = editorialRepository.findAll();

        List<Coincidencia> cAutores = datos.autores().stream()
                .map(n -> CatalogoMatcher.coincidir(n, autores, Autor::getIdAutor, Autor::getNombre, Set.of()))
                .toList();
        List<Coincidencia> cEditoriales = datos.editoriales().stream()
                .map(n -> CatalogoMatcher.coincidir(n, editoriales, Editorial::getIdEditorial, Editorial::getNombre,
                        CatalogoMatcher.RELLENO_EDITORIAL))
                .toList();
        List<Coincidencia> cGeneros = datos.generosSugeridos().stream()
                .map(n -> CatalogoMatcher.coincidir(n, generos, Genero::getIdGenero, Genero::getDescripcion, Set.of()))
                .toList();

        List<String> advertencias = new ArrayList<>();
        if (datos.observaciones() != null) advertencias.add(datos.observaciones());
        if (!datos.esLibro()) advertencias.add("Puede que la foto no sea de un libro: revisá los datos con atención.");
        if (datos.titulo() == null) advertencias.add("No se pudo leer el título.");
        if (datos.autores().isEmpty()) advertencias.add("No se encontraron autores en la foto.");
        if (datos.paginas() == null) advertencias.add("La cantidad de páginas no figura en la foto.");

        return new BorradorLibroResponse(datos.titulo(), datos.paginas(), cAutores, cEditoriales, cGeneros, advertencias);
    }

    private static byte[] leer(MultipartFile foto) {
        if (foto == null || foto.isEmpty()) {
            throw new AnalisisFotoException(HttpStatus.BAD_REQUEST, "FOTO_INVALIDA",
                    "No llegó ninguna foto. Elegí o sacá una foto e intentá de nuevo.");
        }
        try {
            return foto.getBytes();
        } catch (IOException ex) {
            throw new AnalisisFotoException(HttpStatus.BAD_REQUEST, "FOTO_INVALIDA",
                    "No se pudo leer la foto. Intentá subirla de nuevo.");
        }
    }
}
