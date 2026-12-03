package com.MiBiblioteca.biblioteca.service.interfaces;

import java.util.List;

import com.MiBiblioteca.biblioteca.entity.dto.EtiquetaResponse;
import com.MiBiblioteca.biblioteca.entity.dto.SelloRequest;
import com.MiBiblioteca.biblioteca.entity.dto.SelloResponse;

public interface EtiquetaService {

    SelloResponse getSello();

    SelloResponse guardarSello(SelloRequest request);

    /** Todos los libros que tienen o tuvieron etiqueta, en el orden de la hoja. */
    List<EtiquetaResponse> getEtiquetas();

    /** Suma libros a la hoja (los que ya estaban no cambian de lugar). */
    List<EtiquetaResponse> agregarAHoja(List<Long> ids);

    List<EtiquetaResponse> quitarDeHoja(Long idLibro);

    /** Ya se imprimieron: salen de la hoja y quedan con fecha de impresión. */
    List<EtiquetaResponse> marcarImpresas(List<Long> ids);
}
