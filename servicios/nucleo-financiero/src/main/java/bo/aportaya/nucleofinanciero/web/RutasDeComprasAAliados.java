package bo.aportaya.nucleofinanciero.web;

import bo.aportaya.nucleofinanciero.aplicacion.CU13PagarAlAliado;
import bo.aportaya.nucleofinanciero.aplicacion.CU13ReclamoDeCompra;
import bo.aportaya.nucleofinanciero.aplicacion.CU13ReclamoDeCompra.AFavorDe;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarRetencionDeCompra;
import bo.aportaya.nucleofinanciero.web.generado.BilleteraApi;
import bo.aportaya.nucleofinanciero.web.generado.modelo.EntradaReclamoDeCompra;
import bo.aportaya.nucleofinanciero.web.generado.modelo.EntradaResolucionDeReclamo;
import bo.aportaya.nucleofinanciero.web.generado.modelo.SalidaCierreRetencion;
import bo.aportaya.nucleofinanciero.web.generado.modelo.SalidaPagoAlAliado;
import bo.aportaya.nucleofinanciero.web.generado.modelo.SalidaReclamoDeCompra;
import bo.aportaya.nucleofinanciero.web.generado.modelo.SalidaRetencionDeCompra;
import bo.aportaya.nucleofinanciero.web.generado.modelo.SalidaRetencionDeCompraRetencion;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

/**
 * CU-13 / CU-139 · lo que {@code publicidad} le pide a la billetera por una compra en la tienda de aliados (CORR-C
 * H5), aparte de {@link BilleteraController} (al limite de largo del barrido). Servicio a servicio: una sesion de
 * usuario final recibe 403 aunque tenga {@code BILLETERA_OPERAR}, y el caso de uso lo vuelve a exigir.
 */
abstract class RutasDeComprasAAliados extends RutasDeBloqueosDeLaBilletera implements BilleteraApi {

    private static final String SERVICIO = "SERVICIO_PUBLICIDAD";

    private SesionDeLaPeticion sesionDeCompras;
    private ObjectProvider<CU13PagarAlAliado> pagoAlAliado;
    private ObjectProvider<ConsultarRetencionDeCompra> consultaDeCompras;
    private ObjectProvider<CU13ReclamoDeCompra> reclamos;

    /**
     * Por setter: el constructor de {@link BilleteraController} no cambia y Spring lo inyecta antes de atender. Por
     * {@link ObjectProvider} para que los cortes web que no ejercitan estas rutas no tengan que declarar su doble; el
     * arranque completo ({@code ArranqueTest}) prueba que el caso de uso existe.
     */
    @Autowired
    void conPagoAlAliado(
            SesionDeLaPeticion sesion,
            ObjectProvider<CU13PagarAlAliado> pagoAlAliado,
            ObjectProvider<CU13ReclamoDeCompra> reclamos) {
        this.reclamos = reclamos;
        this.sesionDeCompras = sesion;
        this.pagoAlAliado = pagoAlAliado;
    }

    @Autowired
    void conConsultaDeCompras(ObjectProvider<ConsultarRetencionDeCompra> consulta) {
        this.consultaDeCompras = consulta;
    }

    @Override
    @Permiso("SERVICIO_PUBLICIDAD")
    public ResponseEntity<SalidaRetencionDeCompra> consultarRetencionDeCompra(UUID compraId) {
        Traza.marcarCasoDeUso("CU-13", compraId.toString());
        var respuesta = new SalidaRetencionDeCompra().compraId(compraId);
        consultaDeCompras
                .getObject()
                .de(compraId, IdentidadDeServicio.como(sesionDeCompras, SERVICIO))
                .ifPresent(r -> respuesta.setRetencion(new SalidaRetencionDeCompraRetencion()
                        .retencionId(r.id())
                        .estado(SalidaRetencionDeCompraRetencion.EstadoEnum.fromValue(r.estado()))
                        .expiraEn(r.expiraEn().orElse(null))));
        return ResponseEntity.ok(respuesta);
    }

    @Override
    @Permiso("SERVICIO_PUBLICIDAD")
    public ResponseEntity<Void> marcarEjecucionPendiente(UUID retencionId, UUID idempotencyKey) {
        Traza.marcarCasoDeUso("CU-13", retencionId.toString());
        pagoAlAliado
                .getObject()
                .marcarEjecucionPendiente(retencionId, IdentidadDeServicio.como(sesionDeCompras, SERVICIO));
        return ResponseEntity.noContent().build();
    }

    @Override
    @Permiso("SERVICIO_PUBLICIDAD")
    public ResponseEntity<SalidaCierreRetencion> liberarRetencionDeCompra(UUID retencionId, UUID idempotencyKey) {
        Traza.marcarCasoDeUso("CU-13", retencionId.toString());
        return ResponseEntity.ok(MapeoDeBilletera.cierre(
                pagoAlAliado.getObject().liberar(retencionId, IdentidadDeServicio.como(sesionDeCompras, SERVICIO))));
    }

    @Override
    @Permiso("SERVICIO_PUBLICIDAD")
    public ResponseEntity<SalidaPagoAlAliado> pagarAlAliado(UUID retencionId, UUID idempotencyKey) {
        Traza.marcarCasoDeUso("CU-13", retencionId.toString());
        var salida = pagoAlAliado
                .getObject()
                .pagar(retencionId, idempotencyKey.toString(), IdentidadDeServicio.como(sesionDeCompras, SERVICIO));
        return ResponseEntity.ok(new SalidaPagoAlAliado()
                .transaccionId(salida.transaccionId())
                .retencionId(salida.retencionId())
                .montoAlAliado(MapeoDeBilletera.dinero(salida.montoAlAliado()))
                .comision(MapeoDeBilletera.dinero(salida.comision())));
    }

    @Override
    @Permiso("SERVICIO_PUBLICIDAD")
    public ResponseEntity<SalidaReclamoDeCompra> congelarRetencionDeCompra(
            UUID retencionId, UUID idempotencyKey, EntradaReclamoDeCompra cuerpo) {
        Traza.marcarCasoDeUso("CU-13", retencionId.toString());
        return ResponseEntity.ok(salida(reclamos.getObject()
                .congelar(retencionId, cuerpo.getReclamoId(), IdentidadDeServicio.como(sesionDeCompras, SERVICIO))));
    }

    @Override
    @Permiso("SERVICIO_PUBLICIDAD")
    public ResponseEntity<SalidaReclamoDeCompra> resolverReclamoDeCompra(
            UUID retencionId, UUID idempotencyKey, EntradaResolucionDeReclamo cuerpo) {
        Traza.marcarCasoDeUso("CU-13", retencionId.toString());
        return ResponseEntity.ok(salida(reclamos.getObject()
                .resolver(
                        retencionId,
                        cuerpo.getReclamoId(),
                        AFavorDe.valueOf(cuerpo.getaFavorDe().getValue()),
                        idempotencyKey.toString(),
                        IdentidadDeServicio.como(sesionDeCompras, SERVICIO))));
    }

    private static SalidaReclamoDeCompra salida(CU13ReclamoDeCompra.SalidaReclamo r) {
        var salida = new SalidaReclamoDeCompra().retencionId(r.retencionId()).reclamoId(r.reclamoId());
        if (r.aFavorDe() != null) {
            salida.aFavorDe(SalidaReclamoDeCompra.AFavorDeEnum.fromValue(
                            r.aFavorDe().name()))
                    .resueltoEn(r.resueltoEn());
        }
        return salida;
    }
}
