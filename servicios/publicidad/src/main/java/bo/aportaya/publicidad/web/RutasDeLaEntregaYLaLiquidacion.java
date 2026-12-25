package bo.aportaya.publicidad.web;

import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import bo.aportaya.publicidad.aplicacion.CU113EntregarAnuncio;
import bo.aportaya.publicidad.aplicacion.CU114LiquidarPublicidad;
import bo.aportaya.publicidad.aplicacion.ConsultarLiquidacionesPendientes;
import bo.aportaya.publicidad.aplicacion.PropiedadDeAnunciante;
import bo.aportaya.publicidad.web.generado.modelo.EntradaAnuncio;
import bo.aportaya.publicidad.web.generado.modelo.EntradaConversion;
import bo.aportaya.publicidad.web.generado.modelo.EntradaEntrega;
import bo.aportaya.publicidad.web.generado.modelo.EntradaLiquidacion;
import bo.aportaya.publicidad.web.generado.modelo.PaginaDeLiquidacionesPendientes;
import bo.aportaya.publicidad.web.generado.modelo.SalidaAnuncio;
import bo.aportaya.publicidad.web.generado.modelo.SalidaClic;
import bo.aportaya.publicidad.web.generado.modelo.SalidaConsumo;
import bo.aportaya.publicidad.web.generado.modelo.SalidaConversion;
import bo.aportaya.publicidad.web.generado.modelo.SalidaEntrega;
import bo.aportaya.publicidad.web.generado.modelo.SalidaLiquidacion;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * CU-113 (entregar un anuncio y cobrarlo) y CU-114 (consumo y liquidacion), aparte de {@link PublicidadController} (al
 * limite de largo del barrido, como {@code RutasDeComprasAAliados}). Traduce y delega.
 *
 * <p>D8-B (Pablo, 2026-12-10): el usuario con rol ANUNCIANTE opera SOLO lo de su anunciante ({@link PropiedadDeAnunciante}):
 * antes del caso de uso se comprueba que el recurso sea suyo, y la entrega de un anuncio (elige entre TODAS las
 * campanas) queda solo para backoffice. Lo ajeno responde 403 sin tocar el caso de uso.
 */
abstract class RutasDeLaEntregaYLaLiquidacion extends RutasDeComprasAAliados {

    private SesionDeLaPeticion sesionDeEntrega;
    private CU113EntregarAnuncio cu113;
    private CU114LiquidarPublicidad cu114;
    private PropiedadDeAnunciante propiedadDeEntrega;
    private ConsultarLiquidacionesPendientes liquidacionesPendientes;

    /** Por setter: el constructor de {@link PublicidadController} no cambia. */
    @Autowired
    void conEntrega(
            SesionDeLaPeticion sesion,
            CU113EntregarAnuncio cu113,
            CU114LiquidarPublicidad cu114,
            PropiedadDeAnunciante propiedad,
            ConsultarLiquidacionesPendientes pendientes) {
        this.sesionDeEntrega = sesion;
        this.cu113 = cu113;
        this.cu114 = cu114;
        this.propiedadDeEntrega = propiedad;
        this.liquidacionesPendientes = pendientes;
    }

    // ------------------------------------------------------------------ CU-113 --

    @Override
    @Permiso("PUBLICIDAD_CAMPANA_GESTIONAR")
    public ResponseEntity<SalidaAnuncio> programarAnuncio(UUID idempotencyKey, EntradaAnuncio cuerpo) {
        Traza.marcarCasoDeUso("CU-113", cuerpo.getConjuntoAnunciosId().toString());
        propiedadDeEntrega.exigirConjunto(
                cuerpo.getConjuntoAnunciosId(), sesionDeEntrega.actual(), sesionDeEntrega.permisos());
        propiedadDeEntrega.exigirPieza(
                cuerpo.getPiezaCreativaId(), sesionDeEntrega.actual(), sesionDeEntrega.permisos());

        UUID id =
                cu113.programar(cuerpo.getConjuntoAnunciosId(), cuerpo.getPiezaCreativaId(), sesionDeEntrega.actual());

        var respuesta = new SalidaAnuncio();
        respuesta.setAnuncioId(id);
        respuesta.setEstado(SalidaAnuncio.EstadoEnum.PROGRAMADO);
        return ResponseEntity.status(HttpStatus.CREATED).body(respuesta);
    }

    @Override
    @Permiso("PUBLICIDAD_CAMPANA_GESTIONAR")
    public ResponseEntity<SalidaEntrega> entregarAnuncio(UUID espacioId, UUID idempotencyKey, EntradaEntrega cuerpo) {
        Traza.marcarCasoDeUso("CU-113", espacioId.toString());
        // Elige entre TODAS las campanas y cobra a la ganadora: no es de ningun anunciante, solo de backoffice.
        propiedadDeEntrega.exigirBackoffice(sesionDeEntrega.permisos());

        var salida =
                cu113.entregar(MapeoDePublicidad.entrada(espacioId, cuerpo, idempotencyKey), sesionDeEntrega.actual());

        var respuesta = new SalidaEntrega();
        respuesta.setAnuncioId(salida.anuncioId());
        respuesta.setImpresionId(salida.impresionId());
        respuesta.setCosto(MapeoDePublicidad.costo(salida.costo()));
        if (salida.motivo() != null) {
            respuesta.setMotivo(SalidaEntrega.MotivoEnum.fromValue(salida.motivo()));
        }
        return ResponseEntity.ok(respuesta);
    }

    @Override
    @Permiso("PUBLICIDAD_CAMPANA_GESTIONAR")
    public ResponseEntity<SalidaClic> registrarClic(UUID impresionId, UUID idempotencyKey) {
        Traza.marcarCasoDeUso("CU-113", impresionId.toString());
        propiedadDeEntrega.exigirImpresion(impresionId, sesionDeEntrega.actual(), sesionDeEntrega.permisos());

        var salida =
                cu113.registrarClic(impresionId, MapeoDePublicidad.clave(idempotencyKey), sesionDeEntrega.actual());

        var respuesta = new SalidaClic();
        respuesta.setClicId(salida.clicId());
        respuesta.setCosto(MapeoDePublicidad.costo(salida.costo()));
        return ResponseEntity.status(HttpStatus.CREATED).body(respuesta);
    }

    @Override
    @Permiso("PUBLICIDAD_CAMPANA_GESTIONAR")
    public ResponseEntity<SalidaConversion> registrarConversion(UUID idempotencyKey, EntradaConversion cuerpo) {
        Traza.marcarCasoDeUso("CU-113", cuerpo.getTipo().getValue());
        if (cuerpo.getClicId() != null) {
            propiedadDeEntrega.exigirClic(cuerpo.getClicId(), sesionDeEntrega.actual(), sesionDeEntrega.permisos());
        }
        if (cuerpo.getImpresionId() != null) {
            propiedadDeEntrega.exigirImpresion(
                    cuerpo.getImpresionId(), sesionDeEntrega.actual(), sesionDeEntrega.permisos());
        }

        UUID id = cu113.registrarConversion(
                cuerpo.getClicId(),
                cuerpo.getImpresionId(),
                cuerpo.getTipo().getValue(),
                cuerpo.getReferenciaId(),
                sesionDeEntrega.actual());

        var respuesta = new SalidaConversion();
        respuesta.setConversionId(id);
        return ResponseEntity.status(HttpStatus.CREATED).body(respuesta);
    }

    // ------------------------------------------------------------------ CU-114 --

    @Override
    @Permiso("PUBLICIDAD_ANUNCIANTES")
    @PermisoAlternativo({"PUBLICIDAD_CAMPANA_GESTIONAR", "PUBLICIDAD_ADMINISTRAR"})
    public ResponseEntity<SalidaConsumo> consumoDelPeriodo(UUID cuentaId, String periodo) {
        Traza.marcarCasoDeUso("CU-114", periodo);
        propiedadDeEntrega.exigirCuenta(cuentaId, sesionDeEntrega.actual(), sesionDeEntrega.permisos());

        var consumido = cu114.consumoDelPeriodo(cuentaId, periodo, sesionDeEntrega.actual());
        return ResponseEntity.ok(MapeoDePublicidad.consumo(cuentaId, periodo, consumido));
    }

    @Override
    @Permiso("PUBLICIDAD_LIQUIDAR")
    public ResponseEntity<PaginaDeLiquidacionesPendientes> listarLiquidacionesPendientes(
            Integer limite, String despuesDePeriodo, UUID despuesDeCuenta) {
        Traza.marcarCasoDeUso("CU-114", "pendientes");
        return ResponseEntity.ok(MapeoDePublicidad.pendientes(liquidacionesPendientes.pendientes(
                limite,
                Optional.ofNullable(despuesDePeriodo),
                Optional.ofNullable(despuesDeCuenta),
                sesionDeEntrega.actual())));
    }

    @Override
    @Permiso("PUBLICIDAD_LIQUIDAR")
    public ResponseEntity<SalidaLiquidacion> liquidarPeriodo(
            UUID cuentaId, UUID idempotencyKey, EntradaLiquidacion cuerpo) {
        Traza.marcarCasoDeUso("CU-114", cuerpo.getPeriodo());

        var salida = cu114.liquidar(MapeoDePublicidad.liquidacion(cuentaId, cuerpo), sesionDeEntrega.actual());
        return ResponseEntity.status(HttpStatus.CREATED).body(MapeoDePublicidad.liquidada(salida));
    }
}
