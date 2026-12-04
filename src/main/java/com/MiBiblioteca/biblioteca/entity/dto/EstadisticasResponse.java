package com.MiBiblioteca.biblioteca.entity.dto;

import java.time.Instant;
import java.util.List;

import com.MiBiblioteca.biblioteca.enums.EstadoLibro;
import com.MiBiblioteca.biblioteca.enums.TipoLugar;

/**
 * Las estadísticas de toda la biblioteca, calculadas en el momento. Los
 * datos de relleno («-» como país, «Sin editorial») cuentan como faltantes,
 * no como un país o una editorial más. Lo que no se puede calcular todavía
 * (ningún libro con páginas, nadie leyó nada) viene como null o lista vacía.
 */
public record EstadisticasResponse(
        Totales totales,
        Pendientes pendientes,
        /** Los 5 autores con más libros. */
        List<Ranking> autores,
        /** Los 5 géneros con más libros. */
        List<Ranking> generos,
        /** Las 5 editoriales con más libros. */
        List<Ranking> editoriales,
        /** Todos los países de los autores, del que más autores tiene al que menos. */
        List<PaisStat> paises,
        Sexo sexo,
        /** Libros por cantidad de páginas, de los más cortos a los más largos. */
        List<Rango> largos,
        /** Cada lugar en el orden de la pantalla de estantes. */
        List<MuebleStat> muebles,
        Afuera afuera,
        PorCompletar porCompletar,
        Familia familia,
        Records records,
        /** A–Z con la Ñ; «#» al final si hay títulos que empiezan con un número o un signo. */
        List<LetraStat> abecedario,
        Deseados deseados) {

    /**
     * Autores, países, géneros y editoriales cuentan solo los que tienen
     * algún libro. librosConPaginas: cuántos libros tienen las páginas cargadas.
     */
    public record Totales(long libros, long autores, long paginas, long librosConPaginas, long paises,
                          long generos, long editoriales, long muebles, long estantes) { }

    /** leidos: libros que leyó al menos un perfil. paginasSinLeer: de los no leídos que tienen páginas. */
    public record Pendientes(long leidos, long sinLeer, long paginasSinLeer) { }

    public record Ranking(Long id, String nombre, long libros, long paginas) { }

    /** libros: libros con al menos un autor de ese país. */
    public record PaisStat(Long idPais, String nombre, long autores, long libros) { }

    /** Sobre los autores que tienen libros en la biblioteca. */
    public record Sexo(long autoras, long autores, long sinDato, long librosDeAutoras, long librosDeAutores) { }

    /** hasta: inclusive; null en el último rango. */
    public record Rango(String etiqueta, int desde, Integer hasta, long libros) { }

    /**
     * libros: todos los que tienen ahí su lugar habitual (también los que están
     * afuera); fuera: cuántos de esos están afuera ahora. masLleno: null si está vacío.
     */
    public record MuebleStat(Long idBiblioteca, String nombre, TipoLugar tipo, String color, long libros, long fuera,
                             int estantes, int estantesVacios, EstanteStat masLleno) { }

    /** etiqueta: «Estante 2», un nombre propio o null si el lugar tiene una sola parte. */
    public record EstanteStat(Long idUbicacion, String etiqueta, long libros) { }

    /** masAntiguo: el que hace más tiempo que está afuera (null si están todos en su lugar). */
    public record Afuera(long total, long leyendo, long fuera, LibroAfuera masAntiguo) { }

    public record LibroAfuera(Long idLibro, String titulo, EstadoLibro estado, Persona tenedor, Instant fueraDesde) { }

    public record Persona(Long idUsuario, String nombre, String avatar) { }

    /** Qué falta cargar; los autores, con sus nombres para saber a quién completar. */
    public record PorCompletar(long librosSinPaginas, long librosSinGenero, long librosSinEditorial,
                               Nombres autoresSinPais, Nombres autoresSinSexo) { }

    /** total: cuántos son; nombres: los primeros 20 en orden alfabético. */
    public record Nombres(long total, List<Nombre> nombres) { }

    public record Nombre(Long id, String nombre) { }

    /**
     * perfiles: en el orden del selector. compatibilidad: cada par de perfiles
     * que leyó algo, del más compatible al menos. masLeido: null si nadie leyó nada.
     */
    public record Familia(List<PerfilStat> perfiles, List<Compatibilidad> compatibilidad, LibroLeido masLeido) { }

    /**
     * movimientos: acciones que registró (agregar, mover, sacar, devolver, borrar).
     * lecturas: veces que sacó un libro para leerlo. tieneAhora: libros afuera a su cargo.
     * autorFavorito / generoFavorito: entre sus leídos (null si no leyó nada).
     */
    public record PerfilStat(Long idUsuario, String nombre, String avatar, long leidos, long paginasLeidas,
                             long deseados, long movimientos, long lecturas, long tieneAhora,
                             Ranking autorFavorito, Ranking generoFavorito) { }

    /** porcentaje: libros en común sobre todos los que leyó alguno de los dos. */
    public record Compatibilidad(Persona a, Persona b, long enComun, int porcentaje) { }

    public record LibroLeido(Long idLibro, String titulo, List<Persona> lectores) { }

    /**
     * Récords curiosos; cada uno es null si no hay con qué calcularlo.
     * autorFiel: el autor del que hay más páginas. trotamundos: el que más veces
     * cambió de estante. masSacado: el que más veces salió del estante.
     */
    public record Records(LibroRef ladrillo, LibroRef folleto, LibroRef tituloMasLargo, LibroRef tituloMasCorto,
                          Ranking autorFiel, LibroVeces trotamundos, LibroVeces masSacado,
                          long generosPorDescubrir, long generosTotales) { }

    public record LibroRef(Long idLibro, String titulo, Integer paginas) { }

    public record LibroVeces(Long idLibro, String titulo, long veces) { }

    public record LetraStat(String letra, long libros) { }

    /** crecimiento: cuánto crecería la biblioteca, en %, con todos los deseados. */
    public record Deseados(long total, int crecimiento) { }
}
