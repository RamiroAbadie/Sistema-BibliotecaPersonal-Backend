package com.MiBiblioteca.biblioteca.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Configuración de OpenAI, leída de variables de entorno del backend
 * (OPENAI_API_KEY, OPENAI_MODEL...). La clave nunca llega al frontend.
 */
@ConfigurationProperties(prefix = "openai")
public record OpenAiProperties(
        String apiKey,
        String model,
        @DefaultValue("https://api.openai.com/v1") String baseUrl,
        @DefaultValue("high") String imageDetail,
        @DefaultValue("90s") Duration timeout) {

    public boolean configurado() {
        return apiKey != null && !apiKey.isBlank() && model != null && !model.isBlank();
    }

    /** Un record imprime todos sus campos: se redefine para que la clave nunca termine en un log. */
    @Override
    public String toString() {
        return "OpenAiProperties[apiKey=" + (apiKey == null || apiKey.isBlank() ? "(vacía)" : "****")
                + ", model=" + model + ", baseUrl=" + baseUrl + ", imageDetail=" + imageDetail
                + ", timeout=" + timeout + "]";
    }
}
