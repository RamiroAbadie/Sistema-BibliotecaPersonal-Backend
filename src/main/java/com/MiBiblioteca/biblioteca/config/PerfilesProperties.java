package com.MiBiblioteca.biblioteca.config;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Perfiles de la instalación: {@code app.perfiles.nombres} (variable PERFILES
 * en .env, separados por comas, en el orden en que aparecen en el selector).
 * Vacío por defecto: el código y los ejemplos no traen nombres de ninguna familia.
 */
@ConfigurationProperties(prefix = "app.perfiles")
public record PerfilesProperties(@DefaultValue List<String> nombres) {

    /** Tope de perfiles: es una pantalla para elegir de un vistazo. */
    public static final int MAXIMO = 12;
}
