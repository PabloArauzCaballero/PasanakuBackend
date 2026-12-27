package bo.aportaya.nucleofinanciero.web;

import bo.aportaya.nucleofinanciero.aplicacion.AvisoDePagoDeRecarga;
import bo.aportaya.nucleofinanciero.aplicacion.CU174ResolverRecargaSinAcreditar;
import bo.aportaya.nucleofinanciero.aplicacion.CU174ResolverRecargaSinAcreditar.Accion;
import bo.aportaya.nucleofinanciero.aplicacion.CU174ResolverRecargaSinAcreditar.EnBandeja;
import bo.aportaya.nucleofinanciero.web.generado.modelo.EntradaRechazoDeResolucion;
import bo.aportaya.nucleofinanciero.web.generado.modelo.EntradaResolucionDeRecarga;
import bo.aportaya.nucleofinanciero.web.generado.modelo.RecargaSinAcreditar;
import bo.aportaya.nucleofinanciero.web.generado.modelo.RecargasSinAcreditar;
import bo.aportaya.nucleofinanciero.web.generado.modelo.ResolucionDeRecarga;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.web.seguridad.ActorAutenticado;
import bo.aportaya.plataforma.web.seguridad.CuatroOjos;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.Publico;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/** CU-174 · la bandeja de Tesoreria con las recargas cobradas que no se pudieron acreditar. Dos personas, dos tokens. */
abstract class RutasDeRecargasSinAcreditar extends RutasDeConfirmacion {

    private SesionDeLaPeticion sesionDeTesoreria;
    private CuatroOjos cuatroOjos;
    private ObjectProvider<CU174ResolverRecargaSinAcreditar> cu174;
    private ObjectProvider<AvisoDePagoDeRecarga> avisos;

    /** Por setter: el constructor de {@link BilleteraController} no cambia y Spring lo inyecta antes de atender. */
    @Autowired
    void conRecargasSinAcreditar(
            SesionDeLaPeticion sesion,
            CuatroOjos cuatroOjos,
            ObjectProvider<CU174ResolverRecargaSinAcreditar> cu174,
            ObjectProvider<AvisoDePagoDeRecarga> avisos) {
        this.sesionDeTesoreria = sesion;
        this.cuatroOjos = cuatroOjos;
        this.cu174 = cu174;
        this.avisos = avisos;
    }

    /** Si el banco no confirma todavia, 503: la pasarela tiene que insistir. */
    @Override
    @Publico(
            "CU-10: la pasarela no tiene JWT nuestro; se autentica con HMAC-SHA256 + ventana, y el aviso no acredita nada")
    public ResponseEntity<Void> recibirAvisoDeRecarga(
            String proveedorCodigo, String xFirma, String xTimestamp, String body) {
        Traza.marcarCasoDeUso("CU-10", "aviso-de-recarga");
        return ResponseEntity.status(
                        switch (avisos.getObject().recibir(proveedorCodigo, body, xFirma, xTimestamp)) {
                            case NO_AUTENTICO -> HttpStatus.UNAUTHORIZED;
                            case RECIBIDO -> HttpStatus.NO_CONTENT;
                            case REINTENTAR -> HttpStatus.SERVICE_UNAVAILABLE;
                        })
                .build();
    }

    @Override
    @Permiso("TESORERIA_OPERAR")
    @PermisoAlternativo({"AUDITORIA_LEER"})
    public ResponseEntity<RecargasSinAcreditar> listarRecargasSinAcreditar(
            String estado, UUID despuesDe, Integer limite) {
        Traza.marcarCasoDeUso("CU-174", "recargas-sin-acreditar");
        var salida = new RecargasSinAcreditar();
        salida.setItems(
                cu174
                        .getObject()
                        .listar(estado, Optional.ofNullable(despuesDe), limite, sesionDeTesoreria.actual())
                        .stream()
                        .map(RutasDeRecargasSinAcreditar::aWeb)
                        .toList());
        return ResponseEntity.ok(salida);
    }

    @Override
    @Permiso("TESORERIA_OPERAR")
    public ResponseEntity<ResolucionDeRecarga> proponerResolucionDeRecarga(
            UUID idempotencyKey, UUID recargaSinAcreditarId, EntradaResolucionDeRecarga cuerpo) {
        Traza.marcarCasoDeUso("CU-174", recargaSinAcreditarId.toString());
        cuatroOjos.actor();
        var propuesta = cu174.getObject()
                .proponer(
                        recargaSinAcreditarId,
                        Accion.valueOf(cuerpo.getAccion().getValue()),
                        cuerpo.getMotivo(),
                        idempotencyKey,
                        sesionDeTesoreria.actual());
        return ResponseEntity.status(HttpStatus.CREATED).body(aWeb(propuesta));
    }

    @Override
    @Permiso("TESORERIA_OPERAR")
    public ResponseEntity<Void> aprobarResolucionDeRecarga(UUID resolucionId) {
        Traza.marcarCasoDeUso("CU-174", resolucionId.toString());
        exigirOtraPersona(resolucionId);
        cu174.getObject().aprobar(resolucionId, sesionDeTesoreria.actual());
        return ResponseEntity.noContent().build();
    }

    @Override
    @Permiso("TESORERIA_OPERAR")
    public ResponseEntity<Void> rechazarResolucionDeRecarga(UUID resolucionId, EntradaRechazoDeResolucion cuerpo) {
        Traza.marcarCasoDeUso("CU-174", resolucionId.toString());
        exigirOtraPersona(resolucionId);
        cu174.getObject().rechazar(resolucionId, cuerpo.getMotivo(), sesionDeTesoreria.actual());
        return ResponseEntity.noContent().build();
    }

    private void exigirOtraPersona(UUID resolucionId) {
        UUID primero = cu174.getObject().propuestaPor(resolucionId, sesionDeTesoreria.actual());
        cuatroOjos.segundaFirma(ActorAutenticado.registrado(primero, null), CodigoError.de(174, 3));
    }

    private static RecargaSinAcreditar aWeb(EnBandeja e) {
        var r = e.recarga();
        var salida = new RecargaSinAcreditar(
                r.id(),
                r.ordenId(),
                MapeoDeBilletera.dinero(r.monto()),
                r.transaccionProveedor(),
                RecargaSinAcreditar.MotivoEnum.fromValue(r.motivo().name()),
                RecargaSinAcreditar.EstadoEnum.fromValue(r.estado()),
                r.pagadaEn(),
                r.recibidaEn());
        r.resueltaEn().ifPresent(salida::setResueltaEn);
        e.propuesta().map(RutasDeRecargasSinAcreditar::aWeb).ifPresent(salida::setPropuesta);
        return salida;
    }

    private static ResolucionDeRecarga aWeb(bo.aportaya.nucleofinanciero.dominio.ResolucionDeRecarga r) {
        return new ResolucionDeRecarga(
                r.id(),
                ResolucionDeRecarga.AccionEnum.fromValue(r.accion()),
                r.motivo(),
                r.propuestaPor(),
                r.propuestaEn());
    }
}
