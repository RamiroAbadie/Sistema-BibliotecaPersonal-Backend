package com.MiBiblioteca.biblioteca.service.mapper;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/** Utilidades de texto para comparar nombres como los compararía una persona. */
public final class Texto {

    private static final Pattern MARCAS = Pattern.compile("\\p{M}+");
    private static final Pattern NO_ALFANUMERICO = Pattern.compile("[^\\p{L}\\p{N}]+");

    private Texto() { }

    /** "  García  Márquez, G. " → "garcia marquez g". */
    public static String normalizar(String valor) {
        if (valor == null) return "";
        String sinAcentos = MARCAS.matcher(Normalizer.normalize(valor, Normalizer.Form.NFD)).replaceAll("");
        return NO_ALFANUMERICO.matcher(sinAcentos.toLowerCase(Locale.ROOT)).replaceAll(" ").trim();
    }

    /** Trim + espacios internos colapsados; null si queda vacío. */
    public static String limpiar(String valor) {
        if (valor == null) return null;
        String limpio = valor.strip().replaceAll("\\s+", " ");
        return limpio.isEmpty() ? null : limpio;
    }
}
