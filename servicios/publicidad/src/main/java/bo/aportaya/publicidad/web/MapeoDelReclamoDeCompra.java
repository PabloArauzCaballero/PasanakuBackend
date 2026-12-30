package bo.aportaya.publicidad.web;

import bo.aportaya.publicidad.dominio.ReclamoDeCompra;

/** Del reclamo de dominio al del contrato (CU-162). */
final class MapeoDelReclamoDeCompra {

    private MapeoDelReclamoDeCompra() {}

    static bo.aportaya.publicidad.web.generado.modelo.ReclamoDeCompra reclamo(ReclamoDeCompra r) {
        var salida = new bo.aportaya.publicidad.web.generado.modelo.ReclamoDeCompra();
        salida.setReclamoId(r.reclamoId());
        salida.setAbiertoEn(r.abiertoEn());
        salida.setVenceEn(r.venceEn());
        salida.setEstado(bo.aportaya.publicidad.web.generado.modelo.ReclamoDeCompra.EstadoEnum.fromValue(r.estado()));
        salida.setResultado(r.resultado()
                .map(bo.aportaya.publicidad.web.generado.modelo.ReclamoDeCompra.ResultadoEnum::fromValue)
                .orElse(null));
        salida.setMiRespuestaEn(r.miRespuestaEn().orElse(null));
        return salida;
    }
}
