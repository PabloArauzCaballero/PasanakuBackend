package bo.aportaya.aportes.web;

import bo.aportaya.aportes.aplicacion.CU173ResolverPagoSinAplicar;
import bo.aportaya.aportes.aplicacion.CU173ResolverPagoSinAplicar.Accion;
import bo.aportaya.aportes.aplicacion.CU173ResolverPagoSinAplicar.EnBandeja;
import bo.aportaya.aportes.infraestructura.ResolucionDePagoRepositorio.Resolucion;
import bo.aportaya.aportes.web.generado.PagosApi;
import bo.aportaya.aportes.web.generado.modelo.EntradaRechazoDeResolucion;
import bo.aportaya.aportes.web.generado.modelo.EntradaResolucionDePago;
import bo.aportaya.aportes.web.generado.modelo.PagoSinAplicar;
import bo.aportaya.aportes.web.generado.modelo.PagosSinAplicar;
import bo.aportaya.aportes.web.generado.modelo.ResolucionDePago;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.web.seguridad.ActorAutenticado;
import bo.aportaya.plataforma.web.seguridad.CuatroOjos;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/** CU-173 · la bandeja de Tesoreria con los pagos confirmados que no se pudieron acreditar. Dos personas, dos tokens. */
abstract class RutasDePagosSinAplicar implements PagosApi {

    private SesionDeLaPeticion sesionDeTesoreria;
    private CuatroOjos cuatroOjos;
    private CU173ResolverPagoSinAplicar cu173;

    /** Por setter: el constructor de {@link PagosController} no cambia y Spring lo inyecta antes de atender. */
    @Autowired
    void conPagosSinAplicar(SesionDeLaPeticion sesion, CuatroOjos cuatroOjos, CU173ResolverPagoSinAplicar cu173) {
        this.sesionDeTesoreria = sesion;
        this.cuatroOjos = cuatroOjos;
        this.cu173 = cu173;
    }

    @Override
    @Permiso("TESORERIA_OPERAR")
    @PermisoAlternativo({"AUDITORIA_LEER"})
    public ResponseEntity<PagosSinAplicar> listarPagosSinAplicar(String estado, UUID despuesDe, Integer limite) {
        Traza.marcarCasoDeUso("CU-173", "pagos/sin-aplicar");
        var salida = new PagosSinAplicar();
        salida.setItems(
                cu173.listar(estado, Optional.ofNullable(despuesDe), limite, sesionDeTesoreria.actual()).stream()
                        .map(RutasDePagosSinAplicar::aWeb)
                        .toList());
        return ResponseEntity.ok(salida);
    }

    @Override
    @Permiso("TESORERIA_OPERAR")
    public ResponseEntity<ResolucionDePago> proponerResolucionDePago(
            UUID idempotencyKey, UUID pagoSinAplicarId, EntradaResolucionDePago cuerpo) {
        Traza.marcarCasoDeUso("CU-173", pagoSinAplicarId.toString());
        cuatroOjos.actor();
        var propuesta = cu173.proponer(
                pagoSinAplicarId,
                Accion.valueOf(cuerpo.getAccion().getValue()),
                cuerpo.getMotivo(),
                idempotencyKey,
                sesionDeTesoreria.actual());
        return ResponseEntity.status(HttpStatus.CREATED).body(aWeb(propuesta));
    }

    @Override
    @Permiso("TESORERIA_OPERAR")
    public ResponseEntity<Void> aprobarResolucionDePago(UUID resolucionId) {
        Traza.marcarCasoDeUso("CU-173", resolucionId.toString());
        exigirOtraPersona(resolucionId);
        cu173.aprobar(resolucionId, sesionDeTesoreria.actual());
        return ResponseEntity.noContent().build();
    }

    @Override
    @Permiso("TESORERIA_OPERAR")
    public ResponseEntity<Void> rechazarResolucionDePago(UUID resolucionId, EntradaRechazoDeResolucion cuerpo) {
        Traza.marcarCasoDeUso("CU-173", resolucionId.toString());
        exigirOtraPersona(resolucionId);
        cu173.rechazar(resolucionId, cuerpo.getMotivo(), sesionDeTesoreria.actual());
        return ResponseEntity.noContent().build();
    }

    private void exigirOtraPersona(UUID resolucionId) {
        UUID primero = cu173.propuestaPor(resolucionId, sesionDeTesoreria.actual());
        cuatroOjos.segundaFirma(ActorAutenticado.registrado(primero, null), CodigoError.de(173, 3));
    }

    private static PagoSinAplicar aWeb(EnBandeja e) {
        var p = e.pago();
        var salida = new PagoSinAplicar(
                p.id(),
                PagoSinAplicar.MotivoEnum.fromValue(p.motivo().name()),
                PagoSinAplicar.EstadoEnum.fromValue(p.estado()),
                p.recibidoEn(),
                p.ordenId().isPresent()
                        && p.usuarioId().isPresent()
                        && p.monto().isPresent());
        p.monto().map(MapeoDeAportes::dinero).ifPresent(salida::setMonto);
        p.referencia().ifPresent(salida::setReferencia);
        p.ordenId().ifPresent(salida::setOrdenId);
        p.obligacionId().ifPresent(salida::setObligacionId);
        p.resueltoEn().ifPresent(salida::setResueltoEn);
        e.propuesta().map(RutasDePagosSinAplicar::aWeb).ifPresent(salida::setPropuesta);
        return salida;
    }

    private static ResolucionDePago aWeb(Resolucion r) {
        return new ResolucionDePago(
                r.id(),
                ResolucionDePago.AccionEnum.fromValue(r.accion()),
                r.motivo(),
                r.propuestaPor(),
                r.propuestaEn());
    }
}
