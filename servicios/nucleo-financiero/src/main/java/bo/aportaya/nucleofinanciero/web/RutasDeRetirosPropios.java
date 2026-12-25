package bo.aportaya.nucleofinanciero.web;

import bo.aportaya.nucleofinanciero.aplicacion.CerrarClave;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarMisRetiros;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarRepartos;
import bo.aportaya.nucleofinanciero.dominio.MiRetiro;
import bo.aportaya.nucleofinanciero.web.generado.modelo.CierreDeClave;
import bo.aportaya.nucleofinanciero.web.generado.modelo.EntradaCierreDeClave;
import bo.aportaya.nucleofinanciero.web.generado.modelo.MiRetiroDestino;
import bo.aportaya.nucleofinanciero.web.generado.modelo.PaginaDeMisRetiros;
import bo.aportaya.nucleofinanciero.web.generado.modelo.PaginaDeRepartos;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

/** CU-11 y CU-215 · los retiros y los repartos propios, aparte de {@link BilleteraController}, que esta al limite de largo del barrido. */
abstract class RutasDeRetirosPropios extends RutasDeConfirmacion {

    private SesionDeLaPeticion sesionDeRetiros;
    private ObjectProvider<ConsultarMisRetiros> misRetiros;
    private ObjectProvider<ConsultarRepartos> misRepartos;
    private ObjectProvider<CerrarClave> cierres;

    /** Por setter y con {@link ObjectProvider}, como {@link RutasDeComprasAAliados}: no cambia el constructor. */
    @Autowired
    void conMisRetiros(
            SesionDeLaPeticion sesion,
            ObjectProvider<ConsultarMisRetiros> misRetiros,
            ObjectProvider<ConsultarRepartos> misRepartos,
            ObjectProvider<CerrarClave> cierres) {
        this.cierres = cierres;
        this.sesionDeRetiros = sesion;
        this.misRetiros = misRetiros;
        this.misRepartos = misRepartos;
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

    @Override
    @Permiso("BILLETERA_OPERAR")
    public ResponseEntity<CierreDeClave> cerrarClaveDeBilletera(
            UUID cuentaId, UUID idempotencyKey, EntradaCierreDeClave cuerpo) {
        Traza.marcarCasoDeUso("CU-11", "cierre-de-clave");
        return ResponseEntity.ok(cierre(cierres.getObject()
                .dePersona(
                        cuentaId,
                        CerrarClave.Operacion.valueOf(cuerpo.getOperacion().getValue()),
                        idempotencyKey.toString(),
                        sesionDeRetiros.actual())));
    }

    static CierreDeClave cierre(bo.aportaya.nucleofinanciero.dominio.CierreDeClave c) {
        var salida = new CierreDeClave();
        switch (c) {
            case bo.aportaya.nucleofinanciero.dominio.CierreDeClave.Cerrada cerrada ->
                salida.setResultado(CierreDeClave.ResultadoEnum.CERRADA);
            case bo.aportaya.nucleofinanciero.dominio.CierreDeClave.Hecha h -> {
                salida.setResultado(CierreDeClave.ResultadoEnum.HECHA);
                salida.setOperacionId(h.operacionId());
                salida.setEstado(h.estado());
                salida.setMonto(MapeoDeBilletera.dinero(h.monto()));
                salida.setHechaEn(h.hechaEn());
            }
        }
        return salida;
    }

    @Override
    @Permiso("BILLETERA_VER")
    public ResponseEntity<PaginaDeRepartos> listarMisRepartos(Integer limite, UUID despuesDe) {
        Traza.marcarCasoDeUso("CU-215", "propios");
        var pagina = misRepartos
                .getObject()
                .mios(Optional.ofNullable(despuesDe), limite == null ? 20 : limite, sesionDeRetiros.actual());
        return ResponseEntity.ok(MapeoDeRepartos.pagina(pagina, false));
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
