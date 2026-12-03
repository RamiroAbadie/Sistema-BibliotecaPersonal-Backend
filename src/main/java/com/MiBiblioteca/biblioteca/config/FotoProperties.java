package com.MiBiblioteca.biblioteca.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.unit.DataSize;

/**
 * Límites de la foto que se sube para analizar.
 *
 * {@code historial}: cuántas fotos analizadas (con la respuesta de la IA) se
 * conservan para retomar una carga sin volver a pagar el análisis. 0 = no se
 * guarda ninguna.
 */
@ConfigurationProperties(prefix = "app.foto")
public record FotoProperties(@DefaultValue("8MB") DataSize maxSize, @DefaultValue("10") int historial) { }
