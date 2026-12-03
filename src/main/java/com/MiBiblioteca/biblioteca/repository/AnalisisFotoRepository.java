package com.MiBiblioteca.biblioteca.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import com.MiBiblioteca.biblioteca.entity.AnalisisFoto;

public interface AnalisisFotoRepository extends JpaRepository<AnalisisFoto, Long> {

    Optional<AnalisisFoto> findByHashFoto(String hashFoto);

    /** Sin la foto: para listar no hace falta traer los bytes. */
    interface Resumen {
        Long getIdAnalisisFoto();
        String getDatos();
        Instant getUsado();
    }

    List<Resumen> findAllByOrderByUsadoDescIdAnalisisFotoDesc();

    @Query("select a.idAnalisisFoto from AnalisisFoto a order by a.usado desc, a.idAnalisisFoto desc")
    List<Long> idsDelMasRecienteAlMasViejo();

    @Modifying
    @Query("update AnalisisFoto a set a.usado = :usado where a.idAnalisisFoto = :id")
    int marcarUsado(Long id, Instant usado);
}
