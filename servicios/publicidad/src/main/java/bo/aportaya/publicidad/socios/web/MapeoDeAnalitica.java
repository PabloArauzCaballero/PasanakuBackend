package bo.aportaya.publicidad.socios.web;

import bo.aportaya.publicidad.dominio.CalificacionAgregada;
import bo.aportaya.publicidad.socios.aplicacion.CU150AnaliticaDelSocio;
import bo.aportaya.publicidad.socios.dominio.OpinionesDelSocio.Analitica;
import bo.aportaya.publicidad.socios.dominio.OpinionesDelSocio.Resena;
import bo.aportaya.publicidad.socios.dominio.OpinionesDelSocio.Sugerencia;
import bo.aportaya.publicidad.web.generado.modelo.AnaliticaDelSocio;
import bo.aportaya.publicidad.web.generado.modelo.AnaliticaDelSocioSentimiento;
import bo.aportaya.publicidad.web.generado.modelo.AnaliticaDelSocioSugerencias;
import bo.aportaya.publicidad.web.generado.modelo.CalificacionDetallada;
import bo.aportaya.publicidad.web.generado.modelo.CalificacionDetalladaDistribucion;
import bo.aportaya.publicidad.web.generado.modelo.PaginaDeResenas;
import bo.aportaya.publicidad.web.generado.modelo.PaginaDeSugerencias;
import bo.aportaya.publicidad.web.generado.modelo.PuntoDeTendencia;
import bo.aportaya.publicidad.web.generado.modelo.ResenaPublica;
import bo.aportaya.publicidad.web.generado.modelo.SalidaSugerencia;
import bo.aportaya.publicidad.web.generado.modelo.TerminoFrecuente;

/**
 * CU-150 · del caso de uso al contrato. El promedio sale SIEMPRE de {@link CalificacionAgregada} (un decimal,
 * HALF_UP); el autor de una reseña o sugerencia no se identifica (brecha L1-B9: publicidad no tiene su nombre).
 */
public final class MapeoDeAnalitica {

    private MapeoDeAnalitica() {}

    public static CalificacionDetallada calificacion(CalificacionAgregada a) {
        var c = new CalificacionDetallada(
                (int) a.cantidad(),
                new CalificacionDetalladaDistribucion(
                        (int) a.uno(), (int) a.dos(), (int) a.tres(), (int) a.cuatro(), (int) a.cinco()));
        a.promedio().ifPresent(c::promedio);
        return c;
    }

    public static AnaliticaDelSocio analitica(Analitica a) {
        var sugerencias = new AnaliticaDelSocioSugerencias(a.sugerenciasRecibidas(), a.sugerenciasSinLeer());
        a.estrellasDeSugerencias().promedio().ifPresent(sugerencias::promedioEstrellas);
        return new AnaliticaDelSocio(
                a.desde(),
                a.hasta(),
                calificacion(a.socio()),
                calificacion(a.productos()),
                new AnaliticaDelSocioSentimiento(a.positivas(), a.neutras(), a.negativas()),
                a.tendencia().stream()
                        .map(p -> {
                            var punto = new PuntoDeTendencia(
                                    p.semana(), (int) p.calificacion().cantidad(), p.positivas(), p.negativas());
                            p.calificacion().promedio().ifPresent(punto::promedio);
                            return punto;
                        })
                        .toList(),
                a.terminos().stream()
                        .map(t -> new TerminoFrecuente(
                                t.termino(), TerminoFrecuente.PolaridadEnum.fromValue(t.polaridad()), t.menciones()))
                        .toList(),
                sugerencias,
                a.ventasConfirmadas());
    }

    public static ResenaPublica resena(Resena r) {
        return new ResenaPublica(
                        r.id(),
                        r.publicacionId(),
                        r.socioId(),
                        MapeoDeVentas.COMPRADOR,
                        r.estrellasProducto(),
                        r.estrellasSocio(),
                        r.textoFiltrado(),
                        ResenaPublica.EstadoEnum.fromValue(r.estado()),
                        r.creadaEn())
                .texto(r.texto())
                .respuestaSocio(r.respuesta())
                .respondidaEn(r.respondidaEn());
    }

    public static PaginaDeResenas resenas(CU150AnaliticaDelSocio.PaginaDeResenas p) {
        var salida = new PaginaDeResenas(
                p.items().stream().map(MapeoDeAnalitica::resena).toList(), calificacion(p.resumen()));
        p.proximoCursor().ifPresent(salida::proximoCursor);
        return salida;
    }

    public static PaginaDeSugerencias sugerencias(CU150AnaliticaDelSocio.PaginaDeSugerencias p) {
        var salida = new PaginaDeSugerencias(p.items().stream()
                .map((Sugerencia s) -> new SalidaSugerencia(
                        s.id(),
                        s.socioId(),
                        MapeoDeVentas.COMPRADOR,
                        SalidaSugerencia.TipoEnum.fromValue(s.tipo()),
                        s.estrellas(),
                        s.texto(),
                        s.textoFiltrado(),
                        SalidaSugerencia.EstadoEnum.fromValue(s.estado()),
                        s.creadaEn()))
                .toList());
        p.proximoCursor().ifPresent(salida::proximoCursor);
        return salida;
    }
}
