package com.MiBiblioteca.biblioteca.service.interfaces;

import com.MiBiblioteca.biblioteca.entity.dto.EstadisticasResponse;

public interface EstadisticasService {

    /** Las estadísticas de toda la biblioteca y de cada perfil, calculadas en el momento. */
    EstadisticasResponse getEstadisticas();
}
