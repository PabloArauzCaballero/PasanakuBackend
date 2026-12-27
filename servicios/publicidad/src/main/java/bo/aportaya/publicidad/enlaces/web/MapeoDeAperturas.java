package bo.aportaya.publicidad.enlaces.web;

import bo.aportaya.publicidad.enlaces.aplicacion.ConsultarAperturas.Rango;
import bo.aportaya.publicidad.web.generado.modelo.Aperturas;
import bo.aportaya.publicidad.web.generado.modelo.AperturasDelDia;

/** De las aperturas contadas a las del contrato. */
final class MapeoDeAperturas {

    private MapeoDeAperturas() {}

    static Aperturas contrato(Rango r) {
        return new Aperturas(
                r.desde(),
                r.hasta(),
                r.dias().stream()
                        .map(d -> new AperturasDelDia(d.dia(), d.vistas(), d.clics(), d.escaneos(), d.robots()))
                        .toList());
    }
}
