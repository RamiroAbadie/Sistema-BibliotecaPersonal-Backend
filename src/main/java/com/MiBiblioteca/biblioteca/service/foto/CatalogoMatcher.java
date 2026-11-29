package com.MiBiblioteca.biblioteca.service.foto;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

import com.MiBiblioteca.biblioteca.entity.dto.BorradorLibroResponse.Candidato;
import com.MiBiblioteca.biblioteca.entity.dto.BorradorLibroResponse.Coincidencia;
import com.MiBiblioteca.biblioteca.service.mapper.Texto;

/**
 * Compara un nombre leído en la foto contra el catálogo.
 *
 * - Exacta: mismo nombre normalizado (sin mayúsculas, acentos ni puntuación).
 * - Parecida: iniciales compatibles ("G. García Márquez"), un nombre contenido
 *   en otro ("Planeta" / "Editorial Planeta") o errores de tipeo.
 * Si hay una sola exacta se preselecciona; si hay varias iguales (homónimos)
 * o solo parecidas, la persona decide en el formulario.
 */
public final class CatalogoMatcher {

    static final double UMBRAL = 0.6;
    private static final int MAX_CANDIDATOS = 5;

    /** Palabras que no distinguen editoriales entre sí. */
    public static final Set<String> RELLENO_EDITORIAL = Set.of(
            "editorial", "editoriales", "ediciones", "edicion", "editores", "ed", "grupo", "sa", "sl", "srl", "libros");

    private CatalogoMatcher() { }

    public static <T> Coincidencia coincidir(String detectado, List<T> catalogo,
                                             Function<T, Long> id, Function<T, String> nombre, Set<String> relleno) {
        String buscado = Texto.normalizar(detectado);
        List<Puntaje> puntajes = new ArrayList<>();
        for (T item : catalogo) {
            double p = similitud(buscado, Texto.normalizar(nombre.apply(item)), relleno);
            if (p >= UMBRAL) puntajes.add(new Puntaje(new Candidato(id.apply(item), nombre.apply(item)), p));
        }
        puntajes.sort(Comparator.comparingDouble(Puntaje::valor).reversed()
                .thenComparing(x -> x.candidato().nombre()));
        long exactas = puntajes.stream().filter(x -> x.valor() >= 1.0).count();
        List<Candidato> candidatos = puntajes.stream().limit(MAX_CANDIDATOS).map(Puntaje::candidato).toList();
        return new Coincidencia(detectado, exactas == 1, candidatos);
    }

    /** 1.0 = mismo nombre normalizado; 0 = nada en común. */
    static double similitud(String a, String b, Set<String> relleno) {
        if (a.isEmpty() || b.isEmpty()) return 0;
        if (a.equals(b)) return 1.0;

        List<String> ta = tokens(a, relleno);
        List<String> tb = tokens(b, relleno);
        if (!ta.isEmpty() && ta.equals(tb)) return 0.95; // difieren solo en palabras de relleno

        double mejor = levenshteinRatio(a, b) * 0.95;
        if (!ta.isEmpty() && !tb.isEmpty()) {
            mejor = Math.max(mejor, tokenScore(ta, tb));
            String ja = String.join(" ", ta), jb = String.join(" ", tb);
            if (Math.min(ja.length(), jb.length()) >= 4 && (ja.contains(jb) || jb.contains(ja))) {
                mejor = Math.max(mejor, 0.75);
            }
        }
        return Math.min(mejor, 0.95);
    }

    private static List<String> tokens(String normalizado, Set<String> relleno) {
        return Arrays.stream(normalizado.split(" ")).filter(t -> !t.isBlank() && !relleno.contains(t)).toList();
    }

    /**
     * Emparejamiento de palabras: iguales (1), inicial vs palabra (0.8) o casi
     * iguales (ratio). Exige que coincida el apellido (última palabra) para no
     * mezclar autores que solo comparten nombre de pila.
     */
    private static double tokenScore(List<String> ta, List<String> tb) {
        if (parecido(ta.get(ta.size() - 1), tb.get(tb.size() - 1)) < 0.8) return 0;
        List<String> libres = new ArrayList<>(tb);
        double suma = 0;
        for (String t : ta) {
            String elegido = null;
            double mejor = 0;
            for (String u : libres) {
                double p = parecido(t, u);
                if (p > mejor) { mejor = p; elegido = u; }
            }
            if (elegido != null && mejor >= 0.8) {
                suma += mejor;
                libres.remove(elegido);
            }
        }
        return 2 * suma / (ta.size() + tb.size());
    }

    private static double parecido(String t, String u) {
        if (t.equals(u)) return 1;
        if ((t.length() == 1 && u.startsWith(t)) || (u.length() == 1 && t.startsWith(u))) return 0.8;
        if (Math.min(t.length(), u.length()) >= 4) return levenshteinRatio(t, u);
        return 0;
    }

    static double levenshteinRatio(String a, String b) {
        int[] prev = new int[b.length() + 1];
        int[] cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int costo = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + costo);
            }
            int[] tmp = prev; prev = cur; cur = tmp;
        }
        return 1.0 - (double) prev[b.length()] / Math.max(a.length(), b.length());
    }

    private record Puntaje(Candidato candidato, double valor) { }
}
