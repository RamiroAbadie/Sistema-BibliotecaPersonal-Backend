package com.MiBiblioteca.biblioteca.service;

import java.time.Instant;

import org.springframework.stereotype.Component;

import com.MiBiblioteca.biblioteca.entity.EventoLibro;
import com.MiBiblioteca.biblioteca.entity.Libro;
import com.MiBiblioteca.biblioteca.entity.Ubicacion;
import com.MiBiblioteca.biblioteca.entity.Usuario;
import com.MiBiblioteca.biblioteca.enums.TipoEvento;
import com.MiBiblioteca.biblioteca.repository.EventoLibroRepository;

import lombok.RequiredArgsConstructor;

/**
 * Arma y guarda los eventos del historial dentro de la transacción de la
 * operación que los origina: el cambio de estado y su evento se guardan juntos
 * o no se guarda ninguno.
 */
@Component
@RequiredArgsConstructor
public class RegistroEventos {

    private final EventoLibroRepository eventoRepository;

    public Instant ahora() {
        return Instant.now();
    }

    /** Evento a completar con {@link Evento#tenedor}, {@link Evento#origen} y {@link Evento#destino} antes de {@link Evento#guardar}. */
    public Evento nuevo(TipoEvento tipo, Libro libro, Usuario actor, String clientRequestId) {
        EventoLibro e = new EventoLibro();
        e.setTipo(tipo);
        e.setFecha(ahora());
        e.setLibro(libro);
        e.setLibroTitulo(libro.getTitulo());
        e.setActor(actor);
        e.setActorNombre(actor.getNombre());
        e.setClientRequestId(clientRequestId);
        return new Evento(e);
    }

    public final class Evento {
        private final EventoLibro e;

        private Evento(EventoLibro e) {
            this.e = e;
        }

        public Evento tenedor(Usuario u) {
            e.setTenedor(u);
            e.setTenedorNombre(u != null ? u.getNombre() : null);
            return this;
        }

        public Evento origen(Ubicacion u) {
            e.setOrigen(u);
            e.setOrigenBiblioteca(u != null ? u.getBiblioteca().getNombre() : null);
            e.setOrigenEstante(u != null ? u.getEstante() : null);
            e.setOrigenEtiqueta(u != null ? u.etiqueta() : null);
            return this;
        }

        public Evento destino(Ubicacion u) {
            e.setDestino(u);
            e.setDestinoBiblioteca(u != null ? u.getBiblioteca().getNombre() : null);
            e.setDestinoEstante(u != null ? u.getEstante() : null);
            e.setDestinoEtiqueta(u != null ? u.etiqueta() : null);
            return this;
        }

        /** Para ELIMINADO: el evento no apunta al libro que se va a borrar (queda el título). */
        public Evento sinLibro() {
            e.setLibro(null);
            return this;
        }

        public EventoLibro guardar() {
            return eventoRepository.save(e);
        }
    }
}
