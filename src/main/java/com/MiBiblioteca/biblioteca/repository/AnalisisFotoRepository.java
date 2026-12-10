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
        Instant getCreado();
        Instant getUsado();
        Long getIdLibro();
    }

    /**
     * Primero los pendientes de cargar, en el orden en que llegaron las fotos
     * (el de la tanda); después los ya cargados, del más reciente al más viejo.
     */
    @Query("""
            select a.idAnalisisFoto as idAnalisisFoto, a.datos as datos, a.creado as creado, a.usado as usado,
                   a.idLibro as idLibro
            from AnalisisFoto a
            order by case when a.idLibro is null then 0 else 1 end,
                     case when a.idLibro is null then a.creado end asc,
                     a.usado desc, a.idAnalisisFoto asc
            """)
    List<Resumen> listarPendientesPrimero();

    /** Orden de conservación: los pendientes antes que los ya cargados, y dentro de cada grupo los más recientes. */
    @Query("""
            select a.idAnalisisFoto from AnalisisFoto a
            order by case when a.idLibro is null then 0 else 1 end, a.usado desc, a.idAnalisisFoto desc
            """)
    List<Long> idsEnOrdenDeConservacion();

    @Modifying
    @Query("update AnalisisFoto a set a.usado = :usado where a.idAnalisisFoto = :id")
    int marcarUsado(Long id, Instant usado);

    /** Analizados que todavía no se convirtieron en libro. */
    long countByIdLibroIsNull();

    @Modifying
    @Query("update AnalisisFoto a set a.idLibro = :idLibro where a.idAnalisisFoto = :id")
    int marcarCargado(Long id, Long idLibro);
}
