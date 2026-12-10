package bo.aportaya.nucleofinanciero.web;

import bo.aportaya.nucleofinanciero.aplicacion.ConsultarSaldoDelPozo;
import bo.aportaya.nucleofinanciero.web.generado.modelo.Dinero;
import bo.aportaya.nucleofinanciero.web.generado.modelo.SaldoDelPozo;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

/**
 * H3.S1.M5 · lo que {@code aportes} lee del mayor: el saldo del pozo de un grupo. Identidad {@code SERVICIO_APORTES}
 * (ADR-024). Por setter y con {@link ObjectProvider}: el constructor de {@link ContabilidadController} no cambia.
 */
abstract class RutasDelPozoParaAportes extends RutasDelLibroParaErp {

    private SesionDeLaPeticion sesionDelPozo;
    private ObjectProvider<ConsultarSaldoDelPozo> pozo;

    @Autowired
    void conPozoParaAportes(SesionDeLaPeticion sesion, ObjectProvider<ConsultarSaldoDelPozo> pozo) {
        this.sesionDelPozo = sesion;
        this.pozo = pozo;
    }

    @Override
    @Permiso("SERVICIO_APORTES")
    public ResponseEntity<SaldoDelPozo> consultarSaldoDelPozo(UUID grupoId, String moneda) {
        Traza.marcarCasoDeUso("CU-132", grupoId.toString());
        Moneda pedida;
        try {
            pedida = Moneda.valueOf(moneda);
        } catch (IllegalArgumentException desconocida) {
            throw new ErrorDeNegocio(CodigoError.de(132, 4), "La moneda pedida no es BOB ni USD.");
        }
        var saldo = pozo.getObject()
                .de(
                        grupoId,
                        pedida,
                        IdentidadDeServicio.como(sesionDelPozo, "SERVICIO_APORTES"));
        var dinero = new Dinero();
        dinero.setMonto(saldo.monto().setScale(2, java.math.RoundingMode.UNNECESSARY).toPlainString());
        dinero.setMoneda(Dinero.MonedaEnum.fromValue(saldo.moneda().name()));
        var respuesta = new SaldoDelPozo();
        respuesta.setGrupoId(grupoId);
        respuesta.setSaldo(dinero);
        return ResponseEntity.ok(respuesta);
    }
}
