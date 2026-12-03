package com.MiBiblioteca.biblioteca.service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import com.MiBiblioteca.biblioteca.config.PerfilesProperties;
import com.MiBiblioteca.biblioteca.entity.Usuario;
import com.MiBiblioteca.biblioteca.repository.UsuarioRepository;
import com.MiBiblioteca.biblioteca.service.mapper.Texto;

import lombok.RequiredArgsConstructor;

/**
 * Carga los perfiles de la instalación (PERFILES en .env) al arrancar.
 *
 * Idempotente: un nombre que ya existe (sin distinguir mayúsculas ni acentos)
 * se reutiliza tal cual, con su ID, sus leídos, sus deseos y su historial;
 * solo se le actualiza el orden y, si no tenía, se le asigna un avatar. Nunca
 * borra ni renombra perfiles: sacar un nombre de la configuración no borra a
 * nadie. Sin configuración no hace nada.
 */
@Component
@RequiredArgsConstructor
public class PerfilesInicializador implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(PerfilesInicializador.class);

    /** Claves de avatar (color + ícono) que entiende el frontend, en orden de asignación. */
    public static final List<String> AVATARES =
            List.of("sol", "hoja", "luna", "flor", "barco", "taza", "nota", "estrella", "arbol", "pluma", "ancla", "gato");

    private final PerfilesProperties properties;
    private final UsuarioRepository usuarioRepository;
    private final TransactionTemplate transactionTemplate;

    public record Resultado(int configurados, int creados, int existentes) { }

    @Override
    public void run(ApplicationArguments args) {
        if (properties.nombres().stream().allMatch(n -> Texto.limpiar(n) == null)) {
            log.info("Perfiles: no hay PERFILES configurados (ver README: «Perfiles de la casa»)");
            return;
        }
        Resultado r = sincronizar(properties.nombres());
        log.info("Perfiles: {} configurados ({} nuevos, {} ya existían)", r.configurados(), r.creados(), r.existentes());
    }

    public Resultado sincronizar(List<String> configurados) {
        return transactionTemplate.execute(status -> aplicar(limpiar(configurados)));
    }

    private Resultado aplicar(List<String> nombres) {
        List<Usuario> existentes = usuarioRepository.findAll();
        existentes.sort((a, b) -> a.getIdUsuario().compareTo(b.getIdUsuario()));
        // Si hay homónimos de antes, se usa el más viejo
        Map<String, Usuario> porNombre = new HashMap<>();
        for (Usuario u : existentes) porNombre.putIfAbsent(Texto.normalizar(u.getNombre()), u);
        Set<String> avataresUsados = new HashSet<>();
        for (Usuario u : existentes) if (u.getAvatar() != null) avataresUsados.add(u.getAvatar());

        int creados = 0;
        List<Usuario> enOrden = new ArrayList<>();
        for (String nombre : nombres) {
            Usuario u = porNombre.get(Texto.normalizar(nombre));
            if (u == null) {
                u = new Usuario();
                u.setNombre(nombre);
                creados++;
            }
            enOrden.add(u);
        }
        for (int i = 0; i < enOrden.size(); i++) {
            Usuario u = enOrden.get(i);
            if (!Objects.equals(u.getOrden(), i + 1)) u.setOrden(i + 1);
            if (u.getAvatar() == null) {
                u.setAvatar(siguienteAvatar(avataresUsados, i));
                avataresUsados.add(u.getAvatar());
            }
            usuarioRepository.save(u);
        }
        return new Resultado(enOrden.size(), creados, enOrden.size() - creados);
    }

    private static String siguienteAvatar(Set<String> usados, int posicion) {
        return AVATARES.stream().filter(a -> !usados.contains(a)).findFirst()
                .orElse(AVATARES.get(posicion % AVATARES.size()));
    }

    /** Sin vacíos ni repetidos (sin distinguir mayúsculas ni acentos), hasta el máximo. */
    private static List<String> limpiar(List<String> nombres) {
        Map<String, String> unicos = new LinkedHashMap<>();
        for (String n : nombres) {
            String limpio = Texto.limpiar(n);
            if (limpio == null) continue;
            if (limpio.length() > 60) {
                log.warn("Perfiles: se ignora un nombre de más de 60 caracteres");
                continue;
            }
            unicos.putIfAbsent(Texto.normalizar(limpio), limpio);
        }
        if (unicos.size() > PerfilesProperties.MAXIMO) {
            log.warn("Perfiles: se usan los primeros {} de {}", PerfilesProperties.MAXIMO, unicos.size());
        }
        return unicos.values().stream().limit(PerfilesProperties.MAXIMO).toList();
    }
}
