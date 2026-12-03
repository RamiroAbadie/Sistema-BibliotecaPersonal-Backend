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
import com.MiBiblioteca.biblioteca.entity.Pais;
import com.MiBiblioteca.biblioteca.entity.dto.BorradorLibroResponse;
import com.MiBiblioteca.biblioteca.entity.dto.BorradorLibroResponse.Coincidencia;
import com.MiBiblioteca.biblioteca.exceptions.AnalisisFotoException;
import com.MiBiblioteca.biblioteca.repository.AutorRepository;
import com.MiBiblioteca.biblioteca.repository.EditorialRepository;
import com.MiBiblioteca.biblioteca.repository.GeneroRepository;
import com.MiBiblioteca.biblioteca.repository.PaisRepository;
import com.MiBiblioteca.biblioteca.service.foto.OpenAiLibroExtractor.DatosFoto;
import com.MiBiblioteca.biblioteca.service.foto.OpenAiLibroExtractor.FuentePaginas;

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
    private final PaisRepository paisRepository;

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
        List<Pais> paises = paisRepository.findAll();
        DatosFoto datos = extractor.extraer(bytes, mime,
                generos.stream().map(Genero::getDescripcion).sorted().toList(),
                paises.stream().map(Pais::getNombre).sorted().toList());

        if (!datos.esLibro() && datos.titulo() == null && datos.autores().isEmpty()) {
            throw new AnalisisFotoException(HttpStatus.UNPROCESSABLE_ENTITY, "FOTO_SIN_LIBRO",
                    "No encontramos un libro en la foto. Probá con una foto de la tapa, el lomo o la página de créditos.");
        }

        List<Autor> autores = autorRepository.findAll();
        List<Editorial> editoriales = editorialRepository.findAll();

        List<Coincidencia> cAutores = datos.autores().stream()
                .map(a -> CatalogoMatcher.coincidir(a.nombre(), autores, Autor::getIdAutor, Autor::getNombre, Set.of())
                        .conDatos(a.sexo(), paisDelCatalogo(a.pais(), paises)))
                .toList();
        List<Coincidencia> cEditoriales = datos.editoriales().stream()
                .map(e -> CatalogoMatcher.coincidir(e.nombre(), editoriales, Editorial::getIdEditorial, Editorial::getNombre,
                        CatalogoMatcher.RELLENO_EDITORIAL)
                        .conDatos(null, paisDelCatalogo(e.pais(), paises)))
                .toList();
        // Géneros: solo los de la lista fija (tabla genero). El esquema ya lo
        // exige; esto descarta cualquier otro por las dudas, nunca se proponen nuevos.
        List<Coincidencia> cGeneros = datos.generos().stream()
                .map(n -> CatalogoMatcher.coincidir(n, generos, Genero::getIdGenero, Genero::getDescripcion, Set.of()))
                .filter(Coincidencia::exacta)
                .toList();

        List<String> advertencias = new ArrayList<>();
        if (datos.observaciones() != null) advertencias.add(datos.observaciones());
        if (!datos.esLibro()) advertencias.add("Puede que la foto no sea de un libro: revisá los datos con atención.");
        if (datos.titulo() == null) advertencias.add("No se pudo leer el título.");
        if (datos.sinAutor()) advertencias.add("Se identificó como un libro sin autor (anónimo, institucional u obra colectiva): revisalo.");
        else if (datos.autores().isEmpty()) advertencias.add("No se encontraron autores en la foto.");
        if (datos.paginas() == null) advertencias.add("No se encontró la cantidad de páginas.");
        else if (datos.paginasFuente() == FuentePaginas.INTERNET)
            advertencias.add("La cantidad de páginas se buscó en internet y puede variar según la edición: revisala.");
        if (cGeneros.isEmpty()) advertencias.add("No se encontraron géneros para este libro.");

        return new BorradorLibroResponse(datos.titulo(), datos.paginas(),
                datos.paginasFuente() == null ? null : datos.paginasFuente().name(),
                cAutores, datos.sinAutor(), cEditoriales, cGeneros, advertencias);
    }

    /**
     * Si el país coincide exactamente con uno del catálogo (sin mayúsculas ni
     * acentos, o "España" / "Espana"), devuelve el nombre del catálogo para que
     * el formulario lo reconozca; si no, el nombre tal cual (será un país nuevo).
     */
    private static String paisDelCatalogo(String nombre, List<Pais> paises) {
        if (nombre == null) return null;
        Coincidencia c = CatalogoMatcher.coincidir(nombre, paises, Pais::getIdPais, Pais::getNombre, Set.of());
        return c.exacta() ? c.candidatos().get(0).nombre() : nombre;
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
