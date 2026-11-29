package com.MiBiblioteca.biblioteca.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class CorsConfig implements WebMvcConfigurer {

    // Con Docker el frontend y la API se sirven bajo el mismo origen (proxy
    // /api en nginx) y en desarrollo Vite hace de proxy, así que CORS no es
    // necesario en el uso normal. Se mantiene abierto para poder apuntar un
    // frontend de desarrollo directo al backend desde otro dispositivo de la
    // LAN. Sistema doméstico sin autenticación ni cookies (ADR-003).
    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**")
                .allowedOriginPatterns("*")
                .allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE");
    }
}
