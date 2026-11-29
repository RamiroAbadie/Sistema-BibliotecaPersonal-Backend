package com.MiBiblioteca.biblioteca.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.unit.DataSize;

/** Límites de la foto que se sube para analizar. */
@ConfigurationProperties(prefix = "app.foto")
public record FotoProperties(@DefaultValue("8MB") DataSize maxSize) { }
