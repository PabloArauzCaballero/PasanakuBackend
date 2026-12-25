package bo.aportaya.tarifas.web;

import bo.aportaya.tarifas.aplicacion.CU34PublicarTarifario;
import bo.aportaya.tarifas.aplicacion.ConsultarTarifarios;
import bo.aportaya.tarifas.web.generado.modelo.CambioDeTarifario;
import bo.aportaya.tarifas.web.generado.modelo.EntradaPublicacion;
import bo.aportaya.tarifas.web.generado.modelo.SalidaPublicacion;
import bo.aportaya.tarifas.web.generado.modelo.SimulacionDeTarifario;
import bo.aportaya.tarifas.web.generado.modelo.TarifarioEnLista;
import java.math.BigDecimal;
import java.util.UUID;

/** Del historial de tarifarios de la aplicacion al contrato de {@code GET /tarifas/tarifarios}. */
final class MapeoDeTarifarios {

    private MapeoDeTarifarios() {}

    static TarifarioEnLista aLista(ConsultarTarifarios.Tarifario t) {
        var r = new TarifarioEnLista();
        r.setTarifarioId(t.tarifarioId());
        r.setCodigo(t.codigo());
        r.setVersion(t.version());
        r.setNombre(t.nombre());
        r.setEstado(TarifarioEnLista.EstadoEnum.fromValue(t.estado()));
        r.setMonedaBase(TarifarioEnLista.MonedaBaseEnum.fromValue(t.monedaBase()));
        r.setVigenteDesde(t.vigenteDesde());
        r.setVigenteHasta(t.vigenteHasta().orElse(null));
        r.setDiasPreaviso(t.diasPreaviso());
        r.setPublicadoEn(t.publicadoEn().orElse(null));
        r.setTarifarioAnteriorId(t.tarifarioAnteriorId().orElse(null));
        r.setAprobadoPor(t.aprobadoPor().orElse(null));
        r.setActaAprobacion(t.actaAprobacion().orElse(null));
        r.setCambio(t.cambio().map(MapeoDeTarifarios::cambio).orElse(null));
        r.setSimulacion(t.simulacion().map(MapeoDeTarifarios::simulacion).orElse(null));
        return r;
    }

    private static CambioDeTarifario cambio(ConsultarTarifarios.Cambio c) {
        var r = new CambioDeTarifario();
        r.setCambioId(c.cambioId());
        r.setTipoCambio(CambioDeTarifario.TipoCambioEnum.fromValue(c.tipoCambio()));
        r.setRequierePreaviso(c.requierePreaviso());
        r.setDiasPreaviso(c.diasPreaviso());
        r.setFechaAviso(c.fechaAviso().orElse(null));
        r.setCanalAviso(c.canalAviso().orElse(null));
        r.setUsuariosNotificados(c.usuariosNotificados());
        r.setPermiteRescisionSinCosto(c.permiteRescisionSinCosto());
        return r;
    }

    private static SimulacionDeTarifario simulacion(ConsultarTarifarios.Simulacion s) {
        var r = new SimulacionDeTarifario();
        // Cadena, con la moneda del tarifario simulado al lado (contrato 1.1.0, regla 91.1.2).
        r.setDeltaIngresoEstimado(MapeoDeTarifas.importe(s.deltaIngresoEstimado()));
        r.setMoneda(SimulacionDeTarifario.MonedaEnum.fromValue(s.moneda()));
        r.setUsuariosImpactados(s.usuariosImpactados());
        r.setEjecutadaEn(s.ejecutadaEn());
        return r;
    }

    /** Lo que llego al publicar, con quien aprueba ya resuelto de su sesion. */
    static CU34PublicarTarifario.EntradaPublicacion aPublicar(EntradaPublicacion cuerpo, UUID aprobadoPor) {
        return new CU34PublicarTarifario.EntradaPublicacion(
                cuerpo.getTarifarioBaseId(),
                cuerpo.getNombre(),
                cuerpo.getTipoCambio().getValue(),
                cuerpo.getDiasPreaviso(),
                aprobadoPor,
                cuerpo.getActaComite(),
                cuerpo.getUrlPublicacion().toString(),
                cuerpo.getHashDocumento(),
                cuerpo.getCanalAviso(),
                Boolean.TRUE.equals(cuerpo.getPermiteRescisionSinCosto()),
                // El escenario y el resultado de la simulacion de impacto no
                // viajan en el contrato. Van vacios y queda declarado: es un
                // hueco de contrato, no una simulacion que dio cero.
                "{}",
                "{}",
                cuerpo.getDeltaIngresoEstimado() == null
                        ? BigDecimal.ZERO
                        : new BigDecimal(cuerpo.getDeltaIngresoEstimado()),
                cuerpo.getUsuariosImpactados() == null ? 0 : cuerpo.getUsuariosImpactados(),
                // Opcional (contrato 1.1.0): si contradice la moneda del tarifario base, 400 AP-VAL-01.
                cuerpo.getMoneda() == null ? null : cuerpo.getMoneda().getValue());
    }

    static SalidaPublicacion publicada(CU34PublicarTarifario.SalidaPublicacion salida) {
        var respuesta = new SalidaPublicacion();
        respuesta.setTarifarioNuevoId(salida.tarifarioNuevoId());
        respuesta.setCambioId(salida.cambioId());
        respuesta.setVersion(salida.version());
        respuesta.setEstado(SalidaPublicacion.EstadoEnum.fromValue(salida.estado()));
        respuesta.setEntraEnVigencia(salida.entraEnVigencia());
        respuesta.setRequierePreaviso(salida.requierePreaviso());
        return respuesta;
    }
}
