package com.MiBiblioteca.biblioteca.entity.dto;

import java.util.List;

/**
 * Resultado de analizar una foto. No se guarda nada: es un borrador para
 * precargar el formulario. Los campos que no se pudieron leer vienen en null
 * o como lista vacía. La ubicación física nunca se infiere.
 */
public record BorradorLibroResponse(
        String titulo,
        Integer paginas,
        List<Coincidencia> autores,
        List<Coincidencia> editoriales,
        List<Coincidencia> generosSugeridos,
        List<String> advertencias) {

    /**
     * Un nombre leído en la foto y lo que se parece a él en el catálogo.
     * {@code exacta} = hay exactamente un registro con el mismo nombre
     * (ignorando mayúsculas, acentos y puntuación). Si hay varios iguales o
     * solo parecidos, la persona tiene que elegir.
     */
    public record Coincidencia(String nombreDetectado, boolean exacta, List<Candidato> candidatos) { }

    public record Candidato(Long id, String nombre) { }
}
