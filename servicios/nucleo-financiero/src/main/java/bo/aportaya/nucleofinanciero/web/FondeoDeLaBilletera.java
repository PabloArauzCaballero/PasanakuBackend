package bo.aportaya.nucleofinanciero.web;

import bo.aportaya.nucleofinanciero.aplicacion.BandejaDeRetiros;
import bo.aportaya.nucleofinanciero.aplicacion.CU10RecargarSaldo;
import bo.aportaya.nucleofinanciero.aplicacion.CU11RetirarSaldo;
import bo.aportaya.nucleofinanciero.aplicacion.CotizarOperacion;
import bo.aportaya.nucleofinanciero.aplicacion.CuentaPropia;
import bo.aportaya.nucleofinanciero.aplicacion.OrdenesExistentes;
import bo.aportaya.nucleofinanciero.aplicacion.RecargasConProveedor;
import bo.aportaya.nucleofinanciero.aplicacion.SolicitudDeRecarga;
import bo.aportaya.nucleofinanciero.dominio.puertos.SegundoFactor;
import bo.aportaya.nucleofinanciero.web.generado.modelo.CobroQrRecarga;
import bo.aportaya.nucleofinanciero.web.generado.modelo.CuentaDeLaSesion;
import bo.aportaya.nucleofinanciero.web.generado.modelo.EntradaAprobacionRetiro;
import bo.aportaya.nucleofinanciero.web.generado.modelo.EntradaCotizacionOperacion;
import bo.aportaya.nucleofinanciero.web.generado.modelo.EntradaRecarga;
import bo.aportaya.nucleofinanciero.web.generado.modelo.EntradaRetiro;
import bo.aportaya.nucleofinanciero.web.generado.modelo.PaginaRetirosEnRevision;
import bo.aportaya.nucleofinanciero.web.generado.modelo.RetiroEnRevision;
import bo.aportaya.nucleofinanciero.web.generado.modelo.SalidaAcreditacion;
import bo.aportaya.nucleofinanciero.web.generado.modelo.SalidaAprobacionRetiro;
import bo.aportaya.nucleofinanciero.web.generado.modelo.SalidaCotizacionOperacion;
import bo.aportaya.nucleofinanciero.web.generado.modelo.SalidaRecarga;
import bo.aportaya.nucleofinanciero.web.generado.modelo.SalidaRetiro;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

/**
 * Por donde entra y sale el dinero de la billetera: recargas y retiros.
 *
 * <p><b>Todo lo que este servicio no sabe se resuelve antes de abrir la transaccion.</b> El costo
 * lo fija {@code tarifas}, el segundo factor lo comprueba quien guarda las credenciales y el
 * proveedor confirma por su lado: son llamadas de red, y una llamada de red dentro de la
 * transaccion que mueve plata deja el dinero bloqueado esperando a un tercero (invariante 6).
 *
 * <p>Cuando alguna de esas preguntas no obtiene respuesta, la operacion se rechaza. Cobrar cero
 * porque {@code tarifas} no contesto es regalar plata en silencio, y denegar por omision es el
 * invariante 9.
 *
 * <p>Vive aparte del controlador porque el generador agrupa todas las operaciones de
 * {@code /billetera} en una sola interfaz: dos {@code @RestController} registrarian dos veces cada
 * mapeo. Lo que si se puede separar es a donde delega.
 */
@Component
class FondeoDeLaBilletera {

    private final RecargasConProveedor recargas;
    private final bo.aportaya.nucleofinanciero.aplicacion.ConsultarRecarga consultarRecarga;
    private final bo.aportaya.nucleofinanciero.aplicacion.BandejaDeRecargas bandejaDeRecargas;
    private final CU11RetirarSaldo cu11;
    private final CotizarOperacion cotizaciones;
    private final CuentaPropia cuentaPropia;
    private final OrdenesExistentes existentes;
    private final SegundoFactor segundoFactor;
    private final BandejaDeRetiros bandeja;
    private final BigDecimal desdeCuandoSonDosFirmas;

    private final bo.aportaya.nucleofinanciero.aplicacion.ConsultarRetiro consultarRetiro;
    private final jakarta.servlet.http.HttpServletRequest peticion;

    @SuppressWarnings("checkstyle:ParameterNumber")
    FondeoDeLaBilletera(
            RecargasConProveedor recargas,
            bo.aportaya.nucleofinanciero.aplicacion.ConsultarRecarga consultarRecarga,
            bo.aportaya.nucleofinanciero.aplicacion.BandejaDeRecargas bandejaDeRecargas,
            CU11RetirarSaldo cu11,
            CotizarOperacion cotizaciones,
            CuentaPropia cuentaPropia,
            OrdenesExistentes existentes,
            SegundoFactor segundoFactor,
            BandejaDeRetiros bandeja,
            @Value("${aportaya.retiro.doble-aprobacion-desde}") BigDecimal desdeCuandoSonDosFirmas,
            bo.aportaya.nucleofinanciero.aplicacion.ConsultarRetiro consultarRetiro,
            jakarta.servlet.http.HttpServletRequest peticion) {
        this.consultarRetiro = consultarRetiro;
        this.peticion = peticion;
        this.recargas = recargas;
        this.consultarRecarga = consultarRecarga;
        this.bandejaDeRecargas = bandejaDeRecargas;
        this.cu11 = cu11;
        this.cotizaciones = cotizaciones;
        this.cuentaPropia = cuentaPropia;
        this.existentes = existentes;
        this.segundoFactor = segundoFactor;
        this.bandeja = bandeja;
        this.desdeCuandoSonDosFirmas = desdeCuandoSonDosFirmas;
    }

    /** La billetera de la sesion en una moneda: el usuario sale del token, nunca de un parametro. */
    ResponseEntity<CuentaDeLaSesion> cuentaPropia(String moneda, ContextoSesion ctx) {
        bo.aportaya.plataforma.web.traza.Traza.marcarCasoDeUso("CU-13", moneda);
        var respuesta = new CuentaDeLaSesion();
        respuesta.setCuentaId(cuentaPropia.deLaSesion(bo.aportaya.plataforma.dominio.Moneda.valueOf(moneda), ctx));
        respuesta.setMoneda(CuentaDeLaSesion.MonedaEnum.fromValue(moneda));
        respuesta.setEstado("ACTIVA");
        return ResponseEntity.ok(respuesta);
    }

    /** El precio, antes de confirmar: base, comision, impuesto, total, neto y hasta cuando vale. */
    ResponseEntity<SalidaCotizacionOperacion> cotizar(
            UUID clave, EntradaCotizacionOperacion cuerpo, ContextoSesion ctx) {
        cuentaPropia.exigirTitular(cuerpo.getCuentaBilleteraId(), ctx);
        var vista = cotizaciones.cotizar(
                CotizarOperacion.Operacion.valueOf(cuerpo.getOperacion().getValue()),
                cuerpo.getCuentaBilleteraId(),
                MapeoDeBilletera.dinero(cuerpo.getMonto()),
                clave);

        var respuesta = new SalidaCotizacionOperacion();
        vista.cotizacionId().ifPresent(respuesta::setCotizacionId);
        respuesta.setBase(MapeoDeBilletera.dinero(vista.base()));
        respuesta.setComision(MapeoDeBilletera.dinero(vista.comision()));
        respuesta.setImpuesto(MapeoDeBilletera.dinero(vista.impuesto()));
        respuesta.setCostoTotal(MapeoDeBilletera.dinero(vista.total()));
        respuesta.setNeto(MapeoDeBilletera.dinero(vista.neto()));
        vista.validaHasta().ifPresent(respuesta::setValidaHasta);
        respuesta.setGratuita(vista.gratuita());
        return ResponseEntity.ok(respuesta);
    }

    ResponseEntity<SalidaRecarga> solicitarRecarga(UUID clave, EntradaRecarga cuerpo, ContextoSesion ctx) {
        var solicitada = recargas.solicitarConQr(
                new SolicitudDeRecarga(
                        clave.toString(),
                        cuerpo.getCuentaBilleteraId(),
                        MapeoDeBilletera.dinero(cuerpo.getMonto()),
                        bo.aportaya.plataforma.dominio.Dinero.cero(
                                MapeoDeBilletera.dinero(cuerpo.getMonto()).moneda()),
                        cuerpo.getMedio(),
                        Optional.ofNullable(cuerpo.getInstrumentoFondeoId()),
                        Optional.ofNullable(cuerpo.getCotizacionId())),
                ctx);
        var salida = solicitada.salida();

        var respuesta = new SalidaRecarga();
        respuesta.setOrdenRecargaId(salida.ordenRecargaId());
        respuesta.setEstado(salida.estado());
        respuesta.setExpiraEn(salida.expiraEn());
        respuesta.setAcreditara(MapeoDeBilletera.dinero(salida.acreditara()));
        solicitada.qr().ifPresent(qr -> {
            var cobro = new CobroQrRecarga();
            cobro.setContenido(qr.contenido());
            cobro.setOrigen(CobroQrRecarga.OrigenEnum.fromValue(qr.origen()));
            respuesta.setCobroQr(cobro);
        });
        return ResponseEntity.status(HttpStatus.CREATED).body(respuesta);
    }

    /** H4.S2.M1 · la bandeja de recargas para operacion: identificadores, estado e importes con moneda. */
    ResponseEntity<bo.aportaya.nucleofinanciero.web.generado.modelo.PaginaRecargas> listarRecargas(
            Integer limite, String estado, OffsetDateTime despuesDeFecha, UUID despuesDeId, ContextoSesion ctx) {
        bo.aportaya.plataforma.web.traza.Traza.marcarCasoDeUso("CU-10", "bandeja");
        var pagina = bandejaDeRecargas.listar(
                Optional.ofNullable(estado),
                Optional.ofNullable(despuesDeFecha),
                Optional.ofNullable(despuesDeId),
                limite,
                ctx);
        var respuesta = new bo.aportaya.nucleofinanciero.web.generado.modelo.PaginaRecargas();
        respuesta.setItems(
                pagina.items().stream().map(FondeoDeLaBilletera::itemRecarga).toList());
        respuesta.setProximoFecha(pagina.proximoFecha().orElse(null));
        respuesta.setProximoId(pagina.proximoId().orElse(null));
        return ResponseEntity.ok(respuesta);
    }

    /** H4.S2.M1 · la ficha de una recarga para operacion; la IP va al rastro de la lectura (90.2.7). */
    ResponseEntity<bo.aportaya.nucleofinanciero.web.generado.modelo.VistaDeRecargaOperada> verRecargaParaOperacion(
            UUID ordenId, ContextoSesion ctx) {
        bo.aportaya.plataforma.web.traza.Traza.marcarCasoDeUso("CU-10", ordenId.toString());
        var vista = bandejaDeRecargas.ficha(ordenId, peticion.getRemoteAddr(), ctx);
        var respuesta = new bo.aportaya.nucleofinanciero.web.generado.modelo.VistaDeRecargaOperada();
        respuesta.setOrden(itemRecarga(vista.orden()));
        respuesta.setAsientoContableId(vista.asientoId().orElse(null));
        respuesta.setDiscrepancias(vista.discrepancias().stream()
                .map(d -> {
                    var item = new bo.aportaya.nucleofinanciero.web.generado.modelo.DiscrepanciaDeRecarga();
                    item.setTipo(d.tipo());
                    item.setDetectadaEn(d.detectadaEn());
                    return item;
                })
                .toList());
        return ResponseEntity.ok(respuesta);
    }

    private static bo.aportaya.nucleofinanciero.web.generado.modelo.ItemRecarga itemRecarga(
            bo.aportaya.nucleofinanciero.infraestructura.BandejaDeRecargasRepositorio.Fila fila) {
        var item = new bo.aportaya.nucleofinanciero.web.generado.modelo.ItemRecarga();
        item.setOrdenRecargaId(fila.id());
        item.setCuentaBilleteraId(fila.cuentaId());
        item.setEstado(fila.estado());
        item.setMedio(fila.medio());
        item.setBruto(MapeoDeBilletera.dinero(fila.bruto()));
        item.setAcreditara(MapeoDeBilletera.dinero(fila.acreditara()));
        item.setSolicitadaEn(fila.solicitadaEn());
        item.setExpiraEn(fila.expiraEn());
        item.setAcreditadaEn(fila.acreditadaEn().orElse(null));
        return item;
    }

    /** H4.S1.M2 · la orden propia por id (estado, vencimiento y, mientras esta PENDIENTE, su QR). */
    ResponseEntity<SalidaRecarga> verRecarga(UUID ordenId, ContextoSesion ctx) {
        var vista = consultarRecarga.ver(ordenId, ctx);
        var respuesta = new SalidaRecarga();
        respuesta.setOrdenRecargaId(vista.orden().id());
        respuesta.setEstado(vista.orden().estado());
        respuesta.setExpiraEn(vista.orden().expiraEn());
        respuesta.setAcreditara(MapeoDeBilletera.dinero(vista.orden().acreditado()));
        vista.qr().ifPresent(qr -> {
            var cobro = new CobroQrRecarga();
            cobro.setContenido(qr.contenido());
            cobro.setOrigen(CobroQrRecarga.OrigenEnum.fromValue(qr.origen()));
            respuesta.setCobroQr(cobro);
        });
        return ResponseEntity.ok(respuesta);
    }

    ResponseEntity<SalidaAcreditacion> acreditarRecarga(UUID ordenId, ContextoSesion ctx) {
        return acreditacion(recargas.confirmar(ordenId, ctx));
    }

    private static ResponseEntity<SalidaAcreditacion> acreditacion(CU10RecargarSaldo.SalidaAcreditacion salida) {
        var respuesta = new SalidaAcreditacion();
        respuesta.setOrdenRecargaId(salida.ordenRecargaId());
        respuesta.setTransaccionId(salida.transaccionId());
        respuesta.setSaldoDespues(MapeoDeBilletera.dinero(salida.saldoDespues()));
        return ResponseEntity.ok(respuesta);
    }

    /**
     * Si el costo no se pudo cotizar, se rechaza: cobrar cero porque tarifas no respondio es regalar plata.
     *
     * <p>{@code evidenciaMfa} (el JWT de step-up de {@code identidad}) reemplaza a {@code factorMfa}, que se
     * acepta hasta 2026-12-31 por compatibilidad con clientes viejos (H2.S2.M5).
     */
    // factorMfa se acepta hasta 2026-12-31 por compatibilidad con clientes viejos.
    @SuppressWarnings("deprecation")
    ResponseEntity<SalidaRetiro> retirar(UUID clave, EntradaRetiro cuerpo, ContextoSesion ctx) {
        var monto = MapeoDeBilletera.dinero(cuerpo.getMonto());
        var costo = cotizaciones.confirmar(
                CotizarOperacion.Operacion.RETIRO,
                cuerpo.getCuentaBilleteraId(),
                monto,
                clave.toString(),
                Optional.ofNullable(cuerpo.getCotizacionId()),
                existentes.retiro(cuerpo.getCuentaBilleteraId(), clave.toString(), ctx));

        String evidencia = cuerpo.getEvidenciaMfa() != null ? cuerpo.getEvidenciaMfa() : cuerpo.getFactorMfa();
        var salida = cu11.solicitar(
                new CU11RetirarSaldo.EntradaRetiro(
                        clave.toString(),
                        cuerpo.getCuentaBilleteraId(),
                        monto,
                        costo.costo(),
                        cuerpo.getInstrumentoDestinoId(),
                        segundoFactor.verificado(ctx.usuarioId(), evidencia),
                        evidencia != null && !evidencia.isBlank(),
                        monto.monto().compareTo(desdeCuandoSonDosFirmas) >= 0,
                        costo.cotizacionId()),
                ctx);

        var respuesta = new SalidaRetiro();
        respuesta.setOrdenRetiroId(salida.ordenRetiroId());
        respuesta.setEstado(SalidaRetiro.EstadoEnum.fromValue(salida.estado()));
        respuesta.setCostoRetiro(MapeoDeBilletera.dinero(salida.costoRetiro()));
        respuesta.setMontoNeto(MapeoDeBilletera.dinero(salida.montoNeto()));
        respuesta.setRetencionId(salida.retencionId());
        return ResponseEntity.status(HttpStatus.CREATED).body(respuesta);
    }

    /**
     * La bandeja de la segunda aprobacion (ADR-049): solo lo necesario para decidir, sin destino ni
     * datos de la persona (respuesta minima). Sin {@code limite} el contrato ya trae su default.
     */
    ResponseEntity<PaginaRetirosEnRevision> listarRetirosEnRevision(
            Integer limite, OffsetDateTime despuesDeFecha, UUID despuesDeId, ContextoSesion ctx) {
        bo.aportaya.plataforma.web.traza.Traza.marcarCasoDeUso("CU-11", "bandeja");
        var pagina =
                bandeja.enRevision(Optional.ofNullable(despuesDeFecha), Optional.ofNullable(despuesDeId), limite, ctx);

        var respuesta = new PaginaRetirosEnRevision();
        respuesta.setItems(pagina.items().stream()
                .map(FondeoDeLaBilletera::retiroEnRevision)
                .toList());
        respuesta.setProximoFecha(pagina.proximoFecha().orElse(null));
        respuesta.setProximoId(pagina.proximoId().orElse(null));
        return ResponseEntity.ok(respuesta);
    }

    private static RetiroEnRevision retiroEnRevision(BandejaDeRetiros.Fila fila) {
        var item = new RetiroEnRevision();
        item.setOrdenRetiroId(fila.ordenRetiroId());
        item.setCuentaBilleteraId(fila.cuentaId());
        item.setSolicitadaPor(fila.solicitadaPor());
        item.setSolicitado(MapeoDeBilletera.dinero(fila.solicitado()));
        item.setCosto(MapeoDeBilletera.dinero(fila.costo()));
        item.setNeto(MapeoDeBilletera.dinero(fila.neto()));
        item.setMfaVerificado(fila.mfaVerificado());
        item.setSolicitadaEn(fila.solicitadaEn());
        item.setVentanaEnfriamientoHasta(fila.enfriamientoHasta().orElse(null));
        item.setPuedeDecidir(fila.puedeDecidir());
        return item;
    }

    /**
     * La segunda firma (ADR-049). La segregacion solicitante-distinto-de-aprobador la exigen el caso de
     * uso y la base ({@code ck_retiro_doble_aprobacion}). La clave viaja al caso de uso: perder la
     * respuesta y reintentar devuelve el mismo recibo, no un "ya no esta en revision" por una orden
     * que este mismo aprobador acaba de resolver.
     */
    ResponseEntity<SalidaAprobacionRetiro> aprobarRetiro(
            UUID ordenId, UUID clave, EntradaAprobacionRetiro cuerpo, ContextoSesion ctx) {
        bo.aportaya.plataforma.web.traza.Traza.marcarCasoDeUso("CU-11", ordenId.toString());
        // B-20 (EJEC10): la evidencia step-up del aprobador la valida y la consume el caso de uso, en su transaccion.
        var salida = cuerpo.getDesenlace() == EntradaAprobacionRetiro.DesenlaceEnum.AUTORIZADA
                ? cu11.aprobar(ordenId, clave.toString(), cuerpo.getEvidenciaMfa(), ctx)
                : cu11.rechazarRevision(ordenId, cuerpo.getMotivo(), clave.toString(), cuerpo.getEvidenciaMfa(), ctx);

        var respuesta = new SalidaAprobacionRetiro();
        respuesta.setOrdenRetiroId(salida.ordenRetiroId());
        respuesta.setEstado(SalidaAprobacionRetiro.EstadoEnum.fromValue(salida.estado()));
        respuesta.setAprobadaPor(salida.aprobadaPor());
        return ResponseEntity.ok(respuesta);
    }

    /** EJEC10 · la orden de retiro por id, con su destino enmascarado; la IP va al rastro de la lectura (90.2.7). */
    ResponseEntity<bo.aportaya.nucleofinanciero.web.generado.modelo.VistaDeRetiro> consultarRetiro(
            UUID ordenId, boolean puedeAprobar, ContextoSesion ctx) {
        bo.aportaya.plataforma.web.traza.Traza.marcarCasoDeUso("CU-11", ordenId.toString());
        return ResponseEntity.ok(
                MapeoDeBilletera.retiro(consultarRetiro.ver(ordenId, puedeAprobar, peticion.getRemoteAddr(), ctx)));
    }
}
