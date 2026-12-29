package bo.aportaya.nucleofinanciero.web;

import bo.aportaya.nucleofinanciero.aplicacion.ConsultarMovimientosBilletera;
import bo.aportaya.nucleofinanciero.dominio.TextoDelMovimiento;
import bo.aportaya.nucleofinanciero.web.generado.modelo.Dinero;
import bo.aportaya.nucleofinanciero.web.generado.modelo.Importe;
import bo.aportaya.nucleofinanciero.web.generado.modelo.ListaMovimientosBilletera;
import bo.aportaya.nucleofinanciero.web.generado.modelo.MovimientoBilletera;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Optional;

/** El puente entre el {@code Dinero} del contrato y el del dominio. */
final class MapeoDeBilletera {

    private MapeoDeBilletera() {}

    /**
     * Un importe que ENTRA por el contrato. F1.L1.M01 · nunca negativo (regla 91.2.2): el signo lo da la
     * operacion. Lo garantiza el esquema {@code Importe} del contrato (patron sin signo), que el borde valida
     * con 400 AP-VAL-01 y el campo; el esquema {@code Dinero} queda para los saldos de salida, que si tienen
     * signo (las cuentas de sistema con {@code permite_saldo_negativo}). El control se repite aca para un
     * {@code Importe} armado fuera del borde HTTP, que no paso por la validacion del contrato.
     */
    static bo.aportaya.plataforma.dominio.Dinero dinero(Importe valor) {
        BigDecimal monto = new BigDecimal(valor.getMonto());
        if (monto.signum() < 0) {
            throw new jakarta.validation.ConstraintViolationException(
                    "monto: un importe de entrada no puede ser negativo", java.util.Set.of());
        }
        return bo.aportaya.plataforma.dominio.Dinero.de(
                monto, Moneda.valueOf(valor.getMoneda().getValue()));
    }

    static Optional<bo.aportaya.plataforma.dominio.Dinero> dineroOpcional(Importe valor) {
        return Optional.ofNullable(valor).map(MapeoDeBilletera::dinero);
    }

    /** Cero en la misma moneda: un importe ausente no es un importe sin moneda. */
    static bo.aportaya.plataforma.dominio.Dinero ceroSiFalta(Importe valor, Importe referencia) {
        return valor == null
                ? bo.aportaya.plataforma.dominio.Dinero.cero(dinero(referencia).moneda())
                : dinero(valor);
    }

    static Dinero dinero(bo.aportaya.plataforma.dominio.Dinero valor) {
        var salida = new Dinero();
        salida.setMonto(valor.monto().setScale(2, RoundingMode.UNNECESSARY).toPlainString());
        salida.setMoneda(Dinero.MonedaEnum.fromValue(valor.moneda().name()));
        return salida;
    }

    /** El saldo, de quien es y lo comprometido en pozos: lo ausente se OMITE, no se rellena con cero. */
    static bo.aportaya.nucleofinanciero.web.generado.modelo.SaldoBilletera saldo(
            bo.aportaya.nucleofinanciero.aplicacion.ConsultarSaldo.Salida salida) {
        var respuesta = new bo.aportaya.nucleofinanciero.web.generado.modelo.SaldoBilletera();
        respuesta.setCuentaId(salida.cuentaId());
        respuesta.setDisponible(dinero(salida.disponible()));
        respuesta.setRetenido(dinero(salida.retenido()));
        respuesta.setAlCorteDe(salida.alCorteDe());
        respuesta.setTitularId(salida.titularId());
        if (salida.comprometidoEnPozos() != null) {
            respuesta.setComprometidoEnPozos(dinero(salida.comprometidoEnPozos()));
        }
        if (salida.gastable() != null) {
            respuesta.setGastable(dinero(salida.gastable()));
        }
        return respuesta;
    }

    static ListaMovimientosBilletera movimientos(ConsultarMovimientosBilletera.Salida salida) {
        var respuesta = new ListaMovimientosBilletera();
        respuesta.setCuentaId(salida.cuentaId());
        respuesta.setMovimientos(salida.movimientos().stream()
                .map(movimiento -> {
                    var fila = new MovimientoBilletera();
                    fila.setId(movimiento.id());
                    fila.setSentido(MovimientoBilletera.SentidoEnum.fromValue(movimiento.sentido()));
                    fila.setMonto(dinero(movimiento.monto()));
                    fila.setSaldoDisponiblePosterior(dinero(movimiento.saldoDisponiblePosterior()));
                    fila.setSaldoRetenidoPosterior(dinero(movimiento.saldoRetenidoPosterior()));
                    fila.setGlosa(TextoDelMovimiento.legible(movimiento.glosa()));
                    fila.setDescripcion(movimiento.descripcion());
                    fila.setRegistradoEn(movimiento.registradoEn());
                    return fila;
                })
                .toList());
        salida.siguiente().ifPresent(respuesta::setSiguiente);
        return respuesta;
    }

    static bo.aportaya.nucleofinanciero.web.generado.modelo.SalidaRetencion retencion(
            bo.aportaya.nucleofinanciero.aplicacion.CU13RetenerSaldo.SalidaRetencion salida) {
        var respuesta = new bo.aportaya.nucleofinanciero.web.generado.modelo.SalidaRetencion();
        respuesta.setRetencionId(salida.retencionId());
        respuesta.setSaldoDisponible(dinero(salida.saldoDisponible()));
        respuesta.setSaldoRetenido(dinero(salida.saldoRetenido()));
        respuesta.setExpiraEn(salida.expiraEn());
        return respuesta;
    }

    static bo.aportaya.nucleofinanciero.web.generado.modelo.SalidaCierreRetencion cierre(
            bo.aportaya.nucleofinanciero.aplicacion.CU13RetenerSaldo.SalidaCierre salida) {
        var respuesta = new bo.aportaya.nucleofinanciero.web.generado.modelo.SalidaCierreRetencion();
        respuesta.setRetencionId(salida.retencionId());
        respuesta.setEstado(salida.estado());
        respuesta.setSaldoDisponible(dinero(salida.saldoDisponible()));
        respuesta.setSaldoRetenido(dinero(salida.saldoRetenido()));
        return respuesta;
    }

    /** La retencion que se ejecuta con destino: la transaccion que la consumio y el saldo que quedo. */
    static bo.aportaya.nucleofinanciero.web.generado.modelo.SalidaEjecucionDeRetencion ejecucion(
            bo.aportaya.nucleofinanciero.aplicacion.CU13EjecutarConDestino.SalidaEjecucion salida) {
        var respuesta = new bo.aportaya.nucleofinanciero.web.generado.modelo.SalidaEjecucionDeRetencion();
        respuesta.setTransaccionId(salida.transaccionId());
        respuesta.setSaldoDisponible(dinero(salida.saldoDisponible()));
        respuesta.setSaldoRetenido(dinero(salida.saldoRetenido()));
        return respuesta;
    }

    /** La orden de la autoridad, tal como la firma quien la emite. */
    static bo.aportaya.nucleofinanciero.aplicacion.CU17BloquearPorAutoridad.EntradaBloqueo entradaDeBloqueo(
            bo.aportaya.nucleofinanciero.web.generado.modelo.EntradaBloqueo cuerpo) {
        return new bo.aportaya.nucleofinanciero.aplicacion.CU17BloquearPorAutoridad.EntradaBloqueo(
                cuerpo.getCuentaBilleteraId(),
                cuerpo.getAutoridad().getValue(),
                cuerpo.getTipoOrden().getValue(),
                cuerpo.getNumeroOficio(),
                dineroOpcional(cuerpo.getMontoBloqueado()),
                cuerpo.getAlcance().getValue(),
                cuerpo.getDocumentoUrl().toString(),
                cuerpo.getHashDocumento());
    }

    /** El extracto, con el motivo del bloqueo si lo hubo: se dice, no se omite. */
    static bo.aportaya.nucleofinanciero.web.generado.modelo.SalidaExtracto extracto(
            bo.aportaya.nucleofinanciero.aplicacion.CU15EmitirExtracto.SalidaExtracto salida) {
        var respuesta = new bo.aportaya.nucleofinanciero.web.generado.modelo.SalidaExtracto();
        respuesta.setCuentaBilleteraId(salida.cuentaBilleteraId());
        respuesta.setDesde(salida.extracto().desde());
        respuesta.setHasta(salida.extracto().hasta());
        respuesta.setSaldoInicial(dinero(salida.extracto().saldoInicial()));
        respuesta.setTotalDebitos(dinero(salida.extracto().totalDebitos()));
        respuesta.setTotalCreditos(dinero(salida.extracto().totalCreditos()));
        respuesta.setSaldoFinal(dinero(salida.saldoFinal()));
        respuesta.setCantidadMovimientos(salida.cantidadMovimientos());
        respuesta.setHashArchivo(salida.hashArchivo());
        respuesta.setEmitido(salida.emitido());
        respuesta.setMotivoDelBloqueo(salida.motivoDelBloqueo());
        respuesta.setDiasSinCerrar(salida.diasSinCerrar());
        return respuesta;
    }

    /** La retencion: apartar saldo no es moverlo, y por eso lleva su propio motivo. */
    static bo.aportaya.nucleofinanciero.aplicacion.CU13RetenerSaldo.EntradaRetencion entradaDeRetencion(
            bo.aportaya.nucleofinanciero.web.generado.modelo.EntradaRetencion cuerpo) {
        return new bo.aportaya.nucleofinanciero.aplicacion.CU13RetenerSaldo.EntradaRetencion(
                cuerpo.getCuentaBilleteraId(),
                dinero(cuerpo.getMonto()),
                cuerpo.getMotivo(),
                java.util.Optional.ofNullable(cuerpo.getTransaccionOrigenId()),
                java.util.Optional.ofNullable(cuerpo.getReferenciaTipo()),
                java.util.Optional.ofNullable(cuerpo.getReferenciaId()),
                java.util.Optional.ofNullable(cuerpo.getExpiraEn()),
                java.util.Optional.ofNullable(cuerpo.getSocioComercialId()));
    }

    static bo.aportaya.nucleofinanciero.web.generado.modelo.SalidaReverso reverso(
            bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion.SalidaReverso salida) {
        var respuesta = new bo.aportaya.nucleofinanciero.web.generado.modelo.SalidaReverso();
        respuesta.setReversoId(salida.reversoId());
        respuesta.setTransaccionReversoId(salida.transaccionReversoId());
        respuesta.setGeneraObligacionDeRestitucion(salida.generaObligacionDeRestitucion());
        return respuesta;
    }

    static bo.aportaya.nucleofinanciero.web.generado.modelo.SalidaBloqueo bloqueo(
            bo.aportaya.nucleofinanciero.aplicacion.CU17BloquearPorAutoridad.SalidaBloqueo salida) {
        var respuesta = new bo.aportaya.nucleofinanciero.web.generado.modelo.SalidaBloqueo();
        respuesta.setBloqueoId(salida.bloqueoId());
        respuesta.setRetencionId(salida.retencionId());
        respuesta.setMontoBloqueado(dinero(salida.montoBloqueado()));
        respuesta.setSaldoDisponible(dinero(salida.saldoDisponible()));
        return respuesta;
    }

    /** EJEC10 · la orden de retiro para la segunda firma; el destino sale enmascarado de la base. */
    static bo.aportaya.nucleofinanciero.web.generado.modelo.VistaDeRetiro retiro(
            bo.aportaya.nucleofinanciero.aplicacion.ConsultarRetiro.Vista v) {
        var o = v.orden();
        var moneda = bo.aportaya.plataforma.dominio.Moneda.valueOf(o.moneda());
        var salida = new bo.aportaya.nucleofinanciero.web.generado.modelo.VistaDeRetiro();
        salida.setOrdenRetiroId(o.ordenRetiroId());
        salida.setEstado(o.estado());
        salida.setCuentaBilleteraId(o.cuentaBilleteraId());
        salida.setSolicitadaPor(o.solicitadaPor());
        salida.setSolicitado(dinero(bo.aportaya.plataforma.dominio.Dinero.de(o.solicitado(), moneda)));
        salida.setCosto(dinero(bo.aportaya.plataforma.dominio.Dinero.de(o.costo(), moneda)));
        salida.setNeto(dinero(bo.aportaya.plataforma.dominio.Dinero.de(o.neto(), moneda)));
        salida.setMfaVerificado(o.mfaVerificado());
        salida.setMotivoRetencion(o.motivoRetencion());
        salida.setSolicitadaEn(o.solicitadaEn());
        salida.setVentanaEnfriamientoHasta(o.ventanaEnfriamientoHasta());
        var destino = new bo.aportaya.nucleofinanciero.web.generado.modelo.DestinoDeRetiro();
        destino.setTipo(o.destinoTipo());
        destino.setEntidadFinanciera(o.destinoEntidad());
        destino.setEnmascarado(o.destinoEnmascarado());
        destino.setTitularNombre(o.titularNombre());
        destino.setTitularCoincide(o.titularCoincide());
        destino.setMoneda(o.destinoMoneda());
        destino.setUltimoCambioEn(o.destinoVerificadoEn());
        destino.setBloqueadoHasta(o.destinoBloqueadoHasta());
        destino.setEnfriamiento(
                v.enfriamientoVigente()
                        ? bo.aportaya.nucleofinanciero.web.generado.modelo.DestinoDeRetiro.EnfriamientoEnum.VIGENTE
                        : bo.aportaya.nucleofinanciero.web.generado.modelo.DestinoDeRetiro.EnfriamientoEnum.CUMPLIDO);
        salida.setDestino(destino);
        return salida;
    }
}
