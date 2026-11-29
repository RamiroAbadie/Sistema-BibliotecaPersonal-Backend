package com.MiBiblioteca.biblioteca.service.foto;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import org.springframework.http.HttpStatus;

import com.MiBiblioteca.biblioteca.exceptions.AnalisisFotoException;

/**
 * Valida la foto por su contenido (firma de bytes), no por la extensión ni por
 * el Content-Type que declara el navegador. Formatos aceptados: los que admite
 * OpenAI y producen los celulares/navegadores: JPEG, PNG y WEBP.
 */
public final class FotoValidator {

    private FotoValidator() { }

    /** @return el MIME real de la imagen */
    public static String validar(byte[] datos, long maxBytes) {
        if (datos == null || datos.length == 0) {
            throw new AnalisisFotoException(HttpStatus.BAD_REQUEST, "FOTO_INVALIDA", "No llegó ninguna foto. Elegí o sacá una foto e intentá de nuevo.");
        }
        if (datos.length > maxBytes) {
            throw new AnalisisFotoException(HttpStatus.PAYLOAD_TOO_LARGE, "FOTO_DEMASIADO_GRANDE",
                    "La foto pesa más de " + (maxBytes / (1024 * 1024)) + " MB. Probá con una de menor tamaño.");
        }
        String tipo = detectarTipo(datos);
        if (tipo == null) {
            String mensaje = esHeic(datos)
                    ? "Las fotos HEIC no son compatibles. Elegí una foto JPG o PNG, o configurá la cámara en «Más compatible»."
                    : "El archivo no es una imagen compatible. Usá una foto JPG, PNG o WEBP.";
            throw new AnalisisFotoException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "FOTO_FORMATO_INVALIDO", mensaje);
        }
        return tipo;
    }

    static String detectarTipo(byte[] b) {
        if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
            return "image/jpeg";
        }
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};
        if (b.length >= 8 && Arrays.equals(Arrays.copyOf(b, 8), png)) {
            return "image/png";
        }
        if (b.length >= 12 && ascii(b, 0, 4).equals("RIFF") && ascii(b, 8, 4).equals("WEBP")) {
            return "image/webp";
        }
        return null;
    }

    static boolean esHeic(byte[] b) {
        if (b.length < 12 || !ascii(b, 4, 4).equals("ftyp")) return false;
        String marca = ascii(b, 8, 4);
        return marca.startsWith("hei") || marca.startsWith("hev") || marca.equals("mif1") || marca.equals("msf1");
    }

    private static String ascii(byte[] b, int desde, int largo) {
        return new String(b, desde, largo, StandardCharsets.US_ASCII);
    }
}
