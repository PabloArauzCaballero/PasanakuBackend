package bo.aportaya.inversiones.web;

import static bo.aportaya.inversiones.web.MapeoDeInversiones.dinero;

import bo.aportaya.inversiones.aplicacion.CU122ResolverSinRespuesta;
import bo.aportaya.inversiones.aplicacion.CU122ResolverSinRespuesta.Pedido;
import bo.aportaya.inversiones.aplicacion.Suscripcion;
import bo.aportaya.inversiones.aplicacion.VistaDeCierre;
import bo.aportaya.inversiones.aplicacion.VistaSinRespuesta;
import bo.aportaya.inversiones.web.generado.InversionesApi;
import bo.aportaya.inversiones.web.generado.modelo.CierreDeOrden;
import bo.aportaya.inversiones.web.generado.modelo.ConfirmacionDelAliado;
import bo.aportaya.inversiones.web.generado.modelo.EntradaCierreDeOrden;
import bo.aportaya.inversiones.web.generado.modelo.EntradaDescarteDeCierre;
import bo.aportaya.inversiones.web.generado.modelo.ListaDeOrdenesSinRespuesta;
import bo.aportaya.inversiones.web.generado.modelo.OrdenSinRespuesta;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/** CU-122 · las rutas de Tesoreria para las ordenes que el aliado no contesta. Ninguna es de la persona. */
abstract class RutasDeOrdenesSinRespuesta implements InversionesApi {

    private final CU122ResolverSinRespuesta resolver;
    private final SesionDeLaPeticion sesionDeTesoreria;

    RutasDeOrdenesSinRespuesta(CU122ResolverSinRespuesta resolver, SesionDeLaPeticion sesion) {
        this.resolver = resolver;
        this.sesionDeTesoreria = sesion;
    }

    @Override
    @Permiso("TESORERIA_OPERAR")
    public ResponseEntity<ListaDeOrdenesSinRespuesta> listarOrdenesSinRespuesta(Integer limite) {
        Traza.marcarCasoDeUso("CU-122", "sin-respuesta");
        var lista = resolver.listar(limite, sesionDeTesoreria.actual(), OrigenDeLaPeticion.ip());
        var s = new ListaDeOrdenesSinRespuesta();
        lista.ordenes().forEach(f -> s.addOrdenesItem(orden(f)));
        s.setTotal(lista.total());
        return ResponseEntity.ok(s);
    }

    @Override
    @Permiso("TESORERIA_OPERAR")
    public ResponseEntity<CierreDeOrden> pedirCierreDeOrden(
            UUID ordenId, UUID idempotencyKey, EntradaCierreDeOrden cuerpo) {
        Traza.marcarCasoDeUso("CU-122", ordenId.toString());
        var pedido = new Pedido(
                ordenId,
                cuerpo.getDesenlace().getValue(),
                cuerpo.getComprobante(),
                cuerpo.getMotivo(),
                // En «no se invirtio» no hay nada que confirmar: lo que venga de mas no se guarda.
                Optional.ofNullable(cuerpo.getConfirmacion())
                        .filter(c -> cuerpo.getDesenlace() == EntradaCierreDeOrden.DesenlaceEnum.CONFIRMADA)
                        .map(RutasDeOrdenesSinRespuesta::suscripcion));
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(cierre(resolver.solicitar(pedido, idempotencyKey.toString(), sesionDeTesoreria.actual())));
    }

    @Override
    @Permiso("TESORERIA_OPERAR")
    public ResponseEntity<CierreDeOrden> autorizarCierreDeOrden(UUID cierreId, UUID idempotencyKey) {
        Traza.marcarCasoDeUso("CU-122", cierreId.toString());
        return ResponseEntity.ok(cierre(resolver.autorizar(cierreId, sesionDeTesoreria.actual())));
    }

    @Override
    @Permiso("TESORERIA_OPERAR")
    public ResponseEntity<CierreDeOrden> descartarCierreDeOrden(
            UUID cierreId, EntradaDescarteDeCierre cuerpo, UUID idempotencyKey) {
        Traza.marcarCasoDeUso("CU-122", cierreId.toString());
        return ResponseEntity.ok(cierre(resolver.descartar(cierreId, cuerpo.getMotivo(), sesionDeTesoreria.actual())));
    }

    // ------------------------------------------------------------------ forma
    private static Suscripcion suscripcion(ConfirmacionDelAliado c) {
        return new Suscripcion(
                c.getTransaccion(),
                c.getPosicionExterna(),
                new BigDecimal(c.getMonto().getMonto()),
                c.getConstitucion(),
                Optional.ofNullable(c.getFechaValor()),
                Optional.ofNullable(c.getVencimiento()),
                Optional.ofNullable(c.getCuotas()).map(BigDecimal::new),
                Optional.ofNullable(c.getValorCuota()).map(BigDecimal::new));
    }

    private static OrdenSinRespuesta orden(VistaSinRespuesta o) {
        var s = new OrdenSinRespuesta();
        s.setOrdenId(o.ordenId());
        s.setTitularId(o.titularId());
        s.setProductoCodigo(o.productoCodigo());
        s.setTipoDeProducto(OrdenSinRespuesta.TipoDeProductoEnum.fromValue(o.tipoDeProducto()));
        s.setMonto(dinero(o.monto(), o.moneda()));
        s.setEstado(OrdenSinRespuesta.EstadoEnum.fromValue(o.estado()));
        s.setCreadaEn(utc(o.creadaEn()));
        s.setHoras(o.horas());
        s.setConsultas(o.consultas());
        s.setProximaConsulta(
                o.proximaConsulta().map(RutasDeOrdenesSinRespuesta::utc).orElse(null));
        s.setUltimoResultado(o.ultimoResultado()
                .map(OrdenSinRespuesta.UltimoResultadoEnum::fromValue)
                .orElse(null));
        s.setSeCierraAMano(o.seCierraAMano());
        s.setCierre(o.cierre().map(RutasDeOrdenesSinRespuesta::cierre).orElse(null));
        return s;
    }

    private static CierreDeOrden cierre(VistaDeCierre r) {
        var s = new CierreDeOrden();
        s.setCierreId(r.id());
        s.setOrdenId(r.ordenId());
        s.setDesenlace(CierreDeOrden.DesenlaceEnum.fromValue(r.desenlace()));
        s.setComprobante(r.comprobante());
        s.setMotivo(r.motivo());
        s.setEstado(CierreDeOrden.EstadoEnum.fromValue(r.estado()));
        s.setSolicitadaPor(r.solicitadaPor());
        s.setSolicitadaEn(utc(r.solicitadaEn()));
        s.setResueltaPor(r.resueltaPor().orElse(null));
        s.setResueltaEn(r.resueltaEn().map(RutasDeOrdenesSinRespuesta::utc).orElse(null));
        s.setMotivoDescarte(r.motivoDescarte().orElse(null));
        s.setConfirmadaTardeEn(
                r.confirmadaTardeEn().map(RutasDeOrdenesSinRespuesta::utc).orElse(null));
        return s;
    }

    private static OffsetDateTime utc(OffsetDateTime cuando) {
        return cuando.withOffsetSameInstant(ZoneOffset.UTC);
    }
}
