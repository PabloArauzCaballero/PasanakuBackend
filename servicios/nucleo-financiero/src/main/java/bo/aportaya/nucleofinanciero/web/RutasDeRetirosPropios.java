package bo.aportaya.nucleofinanciero.web;

import bo.aportaya.nucleofinanciero.aplicacion.ConsultarMisRetiros;
import bo.aportaya.nucleofinanciero.dominio.MiRetiro;
import bo.aportaya.nucleofinanciero.web.generado.BilleteraApi;
import bo.aportaya.nucleofinanciero.web.generado.modelo.MiRetiroDestino;
import bo.aportaya.nucleofinanciero.web.generado.modelo.PaginaDeMisRetiros;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

/** CU-11 · los retiros propios (2.2.0), aparte de {@link BilleteraController}, que esta al limite de largo del barrido. */
abstract class RutasDeRetirosPropios extends RutasDeRecargasDeLaBilletera implements BilleteraApi {

    private SesionDeLaPeticion sesionDeRetiros;
    private ObjectProvider<ConsultarMisRetiros> misRetiros;

    /** Por setter y con {@link ObjectProvider}, como {@link RutasDeComprasAAliados}: no cambia el constructor. */
    @Autowired
    void conMisRetiros(SesionDeLaPeticion sesion, ObjectProvider<ConsultarMisRetiros> misRetiros) {
        this.sesionDeRetiros = sesion;
        this.misRetiros = misRetiros;
    }

    @Override
    @Permiso("BILLETERA_VER")
    public ResponseEntity<PaginaDeMisRetiros> listarMisRetiros(UUID cuentaId, Integer limite, String cursor) {
        Traza.marcarCasoDeUso("CU-11", cuentaId.toString());
        var pagina = misRetiros
                .getObject()
                .listar(cuentaId, limite == null ? 20 : limite, Optional.ofNullable(cursor), sesionDeRetiros.actual());
        var respuesta = new PaginaDeMisRetiros();
        respuesta.setItems(
                pagina.items().stream().map(RutasDeRetirosPropios::retiro).toList());
        pagina.proximoCursor().ifPresent(respuesta::setProximoCursor);
        return ResponseEntity.ok(respuesta);
    }

    @Override
    @Permiso("BILLETERA_VER")
    public ResponseEntity<bo.aportaya.nucleofinanciero.web.generado.modelo.MiRetiro> verMiRetiro(
            UUID cuentaId, UUID ordenId) {
        Traza.marcarCasoDeUso("CU-11", ordenId.toString());
        return ResponseEntity.ok(retiro(misRetiros.getObject().ver(cuentaId, ordenId, sesionDeRetiros.actual())));
    }

    static bo.aportaya.nucleofinanciero.web.generado.modelo.MiRetiro retiro(MiRetiro r) {
        var destino = new MiRetiroDestino();
        destino.setEntidadFinanciera(r.entidadFinanciera());
        destino.setEnmascarado(r.enmascarado());
        var salida = new bo.aportaya.nucleofinanciero.web.generado.modelo.MiRetiro();
        salida.setOrdenRetiroId(r.ordenId());
        salida.setEstado(bo.aportaya.nucleofinanciero.web.generado.modelo.MiRetiro.EstadoEnum.fromValue(r.estado()));
        salida.setMonto(MapeoDeBilletera.dinero(r.solicitado()));
        salida.setCostoRetiro(MapeoDeBilletera.dinero(r.costo()));
        salida.setMontoNeto(MapeoDeBilletera.dinero(r.neto()));
        salida.setSolicitadoEn(r.solicitadoEn());
        r.resueltoEn().ifPresent(salida::setResueltoEn);
        salida.setDestino(destino);
        return salida;
    }
}
