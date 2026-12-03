package com.MiBiblioteca.biblioteca.entity.dto;

import java.util.List;

import com.MiBiblioteca.biblioteca.enums.Sexo;

/**
 * Resultado de analizar una foto: un borrador para precargar el formulario
 * (no se guarda ningún libro). Los campos que no se encontraron vienen en null
 * o como lista vacía. La ubicación física nunca se infiere.
 *
 * {@code paginasFuente}: "FOTO" si la cantidad estaba impresa, "INTERNET" si
 * se buscó (puede variar según la edición).
 *
 * {@code sinAutor}: la IA reconoció una obra sin autor personal (anónima,
 * institucional o colectiva); {@code autores} viene vacía. No es lo mismo que
 * "no se encontraron autores" (sinAutor false y autores vacía).
 *
 * {@code analisisId}: el análisis en el historial (null si no se pudo guardar).
 * {@code reutilizado}: true si no se llamó a la IA porque esta foto ya estaba
 * analizada; la coincidencia con el catálogo sí se recalcula.
 */
public record BorradorLibroResponse(
        String titulo,
        Integer paginas,
        String paginasFuente,
        List<Coincidencia> autores,
        boolean sinAutor,
        List<Coincidencia> editoriales,
        List<Coincidencia> generosSugeridos,
        List<String> advertencias,
        Long analisisId,
        boolean reutilizado) {

    /**
     * Un nombre detectado y lo que se parece a él en el catálogo.
     * {@code exacta} = hay exactamente un registro con el mismo nombre
     * (ignorando mayúsculas, acentos y puntuación). Si hay varios iguales o
     * solo parecidos, la persona tiene que elegir.
     *
     * {@code sexo} (solo autores) y {@code pais} (autores y editoriales) son
     * datos buscados para precargar el alta si resulta ser un registro nuevo;
     * {@code pais} usa el nombre del catálogo cuando coincide con uno existente.
     */
    public record Coincidencia(String nombreDetectado, boolean exacta, List<Candidato> candidatos,
                               Sexo sexo, String pais) {

        public Coincidencia(String nombreDetectado, boolean exacta, List<Candidato> candidatos) {
            this(nombreDetectado, exacta, candidatos, null, null);
        }

        public Coincidencia conDatos(Sexo sexo, String pais) {
            return new Coincidencia(nombreDetectado, exacta, candidatos, sexo, pais);
        }
    }

    public record Candidato(Long id, String nombre) { }
}
