package com.MiBiblioteca.biblioteca.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.unit.DataSize;

/**
 * Límites de la foto que se sube para analizar.
 *
 * {@code historial}: cuántas fotos analizadas (con la respuesta de la IA) se
 * conservan para retomar una carga sin volver a pagar el análisis. 0 = no se
 * guarda ninguna. También es el tope de fotos esperando en la cola (cada una
 * termina en el historial).
 *
 * {@code simultaneos}: cuántas fotos de la cola se analizan a la vez. Cada una
 * es una consulta independiente a la IA, igual que una foto sola: más
 * simultáneos terminan antes una tanda, pero pueden toparse con el límite de
 * solicitudes por minuto de la cuenta de OpenAI.
 *
 * {@code esperaReintento}: si OpenAI está saturado (límite por minuto, error de
 * su lado o sin conexión), una foto de la cola se reintenta sola después de
 * esta espera y de tres veces esta espera.
 */
@ConfigurationProperties(prefix = "app.foto")
public record FotoProperties(@DefaultValue("8MB") DataSize maxSize, @DefaultValue("50") int historial,
                             @DefaultValue("4") int simultaneos, @DefaultValue("15s") Duration esperaReintento) {

    public FotoProperties {
        if (simultaneos < 1) simultaneos = 1;
        if (esperaReintento == null || esperaReintento.isNegative()) esperaReintento = Duration.ofSeconds(15);
    }
}
