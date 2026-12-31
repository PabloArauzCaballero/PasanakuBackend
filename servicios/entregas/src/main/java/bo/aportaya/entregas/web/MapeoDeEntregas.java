package bo.aportaya.entregas.web;

import bo.aportaya.entregas.aplicacion.ConsultarEntregas;
import bo.aportaya.entregas.aplicacion.ConsultarMiCobro;
import bo.aportaya.entregas.aplicacion.CuentaDestinoConfirmada;
import bo.aportaya.entregas.aplicacion.RevisarCuentaPorDecidir;
import bo.aportaya.entregas.dominio.CuentaPorDecidir;
import bo.aportaya.entregas.dominio.LigaduraDeCuenta;
import bo.aportaya.entregas.web.generado.modelo.CuentaPorConfirmar;
import bo.aportaya.entregas.web.generado.modelo.CuentaPorVerificar;
import bo.aportaya.entregas.web.generado.modelo.Dinero;
import bo.aportaya.entregas.web.generado.modelo.EntregaDetenida;
import bo.aportaya.entregas.web.generado.modelo.EntregaEnLista;
import bo.aportaya.entregas.web.generado.modelo.EstadoDeEntrega;
import bo.aportaya.entregas.web.generado.modelo.FondeoDeLaEntrega;
import bo.aportaya.entregas.web.generado.modelo.LigaduraDeCuentaDestino;
import bo.aportaya.entregas.web.generado.modelo.LineaDeDeduccion;
import bo.aportaya.entregas.web.generado.modelo.MiCobro;
import bo.aportaya.entregas.web.generado.modelo.MiCobroCuentaDestino;
import bo.aportaya.entregas.web.generado.modelo.MiCobroEntrega;
import bo.aportaya.entregas.web.generado.modelo.OrdenVivaDeEntrega;
import bo.aportaya.entregas.web.generado.modelo.PaginaDeEntregas;
import bo.aportaya.entregas.web.generado.modelo.PaginaDeEntregasDetenidas;
import bo.aportaya.entregas.web.generado.modelo.RechazoQueSeRevisa;
import bo.aportaya.entregas.web.generado.modelo.VistaDeEntrega;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.TextoSinDatosPersonales;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/** El puente entre el {@code Dinero} del contrato y el del dominio. */
final class MapeoDeEntregas {

    private MapeoDeEntregas() {}

    static bo.aportaya.plataforma.dominio.Dinero dinero(Dinero valor) {
        return bo.aportaya.plataforma.dominio.Dinero.de(
                new BigDecimal(valor.getMonto()),
                Moneda.valueOf(valor.getMoneda().getValue()));
    }

    static CuentaPorVerificar cuenta(RevisarCuentaPorDecidir.Vista vista) {
        CuentaPorDecidir c = vista.cuenta();
        var salida = new CuentaPorVerificar();
        salida.setCuentaId(c.id());
        salida.setNumeroEnmascarado(c.numeroEnmascarado());
        salida.setEntidadFinanciera(TextoSinDatosPersonales.de(c.entidad())); // la escribio la persona
        salida.setTipoCuenta(CuentaPorVerificar.TipoCuentaEnum.fromValue(c.tipo()));
        salida.setMoneda(CuentaPorVerificar.MonedaEnum.fromValue(c.moneda()));
        salida.setEstado(CuentaPorVerificar.EstadoEnum.fromValue(c.estado()));
        salida.setHuella(c.huella());
        vista.rechazo().ifPresent(r -> {
            var previo = new RechazoQueSeRevisa();
            previo.setMotivo(r.motivo());
            previo.setEntidadFinanciera(r.entidad());
            previo.setTipoCuenta(r.tipo());
            previo.setMoneda(r.moneda());
            salida.setRechazoPrevio(previo);
        });
        return salida;
    }

    static Dinero dinero(bo.aportaya.plataforma.dominio.Dinero valor) {
        var salida = new Dinero();
        salida.setMonto(valor.monto().setScale(2, RoundingMode.UNNECESSARY).toPlainString());
        salida.setMoneda(Dinero.MonedaEnum.fromValue(valor.moneda().name()));
        return salida;
    }

    /** Un importe de la base con su moneda (columna al lado, regla 91.1.2); nulo si no hay. */
    static Dinero dinero(BigDecimal monto, String moneda) {
        return monto == null ? null : dinero(bo.aportaya.plataforma.dominio.Dinero.de(monto, Moneda.valueOf(moneda)));
    }

    static PaginaDeEntregasDetenidas detenidas(List<bo.aportaya.entregas.dominio.EntregaDetenida> filas, int limite) {
        var salida = new PaginaDeEntregasDetenidas();
        salida.setItems(filas.stream()
                .map(d -> {
                    boolean fallida = "FALLIDA".equals(d.estado());
                    var x = new EntregaDetenida();
                    x.setPeriodoId(d.periodoId());
                    x.setGrupoId(d.grupoId());
                    x.setSituacion(
                            fallida ? EntregaDetenida.SituacionEnum.FALLIDA : EntregaDetenida.SituacionEnum.ATASCADA);
                    x.setMotivo(d.motivo());
                    x.setIntentos(d.intentos());
                    x.setDesde(d.desde());
                    x.setProximoIntentoEn(fallida ? null : d.proximoIntentoEn());
                    x.setRetomaPedidaPor(d.pedidaPor());
                    x.setRetomaPedidaEn(d.pedidaEn());
                    x.setMotivoDeLaRetoma(d.motivoDeLaRetoma());
                    return x;
                })
                .toList());
        if (filas.size() == limite) {
            salida.setProximo(filas.get(limite - 1).periodoId());
        }
        return salida;
    }

    static VistaDeEntrega vista(ConsultarEntregas.Vista v) {
        var d = v.detalle();
        var salida = new VistaDeEntrega();
        salida.setEntregaId(d.id());
        salida.setEstado(EstadoDeEntrega.fromValue(d.estado()));
        salida.setGrupoId(d.grupoId());
        salida.setPeriodoId(d.periodoId());
        salida.setTurnoId(d.turnoId());
        salida.setCupoId(d.cupoId());
        salida.setBeneficiarioId(d.beneficiarioId());
        salida.setFechaProgramada(d.fechaProgramada());
        salida.setMetodoDesembolso(d.metodoDesembolso());
        salida.setBruto(dinero(d.bruto(), d.moneda()));
        salida.setDeducciones(v.deducciones().stream()
                .map(x -> {
                    var linea = new LineaDeDeduccion();
                    linea.setTipo(x.tipo());
                    linea.setDescripcion(x.descripcion());
                    linea.setMonto(dinero(x.monto(), d.moneda()));
                    linea.setEsObligatoria(x.esObligatoria());
                    linea.setReferenciaOrigenId(x.referenciaOrigenId());
                    return linea;
                })
                .toList());
        salida.setTotalDeducciones(dinero(d.totalDeducciones(), d.moneda()));
        salida.setNeto(dinero(d.neto(), d.moneda()));
        salida.setMoneda(VistaDeEntrega.MonedaEnum.fromValue(d.moneda()));
        if (d.fondeoEstado() != null) {
            var f = new FondeoDeLaEntrega();
            f.setEstado(FondeoDeLaEntrega.EstadoEnum.fromValue(d.fondeoEstado()));
            f.setPozo(dinero(d.pozo(), d.moneda()));
            f.setConfirmado(dinero(d.confirmado(), d.moneda()));
            f.setCubiertoMutual(dinero(d.cubiertoMutual(), d.moneda()));
            f.setPendiente(dinero(d.pendiente(), d.moneda()));
            f.setFondeadaPor(d.fondeadaPor());
            f.setFondeadaEn(d.fondeadaEn());
            salida.setFondeo(f);
        }
        salida.setAutorizadaPor(d.autorizadaPor());
        salida.setAutorizadaEn(d.autorizadaEn());
        salida.setEjecutadaPor(d.ejecutadaPor());
        if (d.ordenId() != null) {
            var o = new OrdenVivaDeEntrega();
            o.setOrdenId(d.ordenId());
            o.setEstado(d.ordenEstado());
            o.setMonto(dinero(d.ordenMonto(), d.moneda()));
            o.setCreadaEn(d.ordenCreadaEn());
            salida.setOrdenViva(o);
        }
        salida.setPuedoAutorizar(v.puedoAutorizar());
        salida.setPuedoEmitir(v.puedoEmitir());
        return salida;
    }

    static PaginaDeEntregas pagina(ConsultarEntregas.Pagina p) {
        var salida = new PaginaDeEntregas();
        salida.setItems(p.items().stream()
                .map(f -> {
                    var item = new EntregaEnLista();
                    item.setEntregaId(f.id());
                    item.setEstado(EstadoDeEntrega.fromValue(f.estado()));
                    item.setGrupoId(f.grupoId());
                    item.setPeriodoId(f.periodoId());
                    item.setTurnoId(f.turnoId());
                    item.setBeneficiarioId(f.beneficiarioId());
                    item.setBruto(dinero(f.bruto(), f.moneda()));
                    item.setNeto(dinero(f.neto(), f.moneda()));
                    item.setFechaProgramada(f.fechaProgramada());
                    item.setAutorizadaPor(f.autorizadaPor());
                    item.setTieneOrdenViva(f.conOrdenViva());
                    return item;
                })
                .toList());
        salida.setProximoFecha(p.proximoFecha().orElse(null));
        salida.setProximoId(p.proximoId().orElse(null));
        salida.setOmitidasSinTitular(p.omitidasSinTitular());
        return salida;
    }

    /** B-34 · la vista del beneficiario: cuenta enmascarada y su entrega con las lineas; turnoNumero nulo (2.4.0). */
    static MiCobro miCobro(ConsultarMiCobro.MiCobro c) {
        var salida = new MiCobro();
        salida.setGrupoId(c.grupoId());
        salida.setEnProceso(c.turnoEnProceso().isPresent());
        c.turnoEnProceso().ifPresent(salida::setTurnoId);
        c.cuenta().ifPresent(x -> {
            var cuenta = new MiCobroCuentaDestino();
            cuenta.setCuentaId(x.id());
            cuenta.setNumeroEnmascarado(x.numeroEnmascarado());
            cuenta.setEntidadFinanciera(x.entidadFinanciera());
            cuenta.setEstado(MiCobroCuentaDestino.EstadoEnum.fromValue(x.estado()));
            cuenta.setDisponibleDesde(x.bloqueadaHasta());
            salida.setCuentaDestino(cuenta);
        });
        c.entrega().ifPresent(x -> {
            salida.setTurnoId(x.turnoId());
            var entrega = new MiCobroEntrega();
            entrega.setEntregaId(x.id());
            entrega.setEstado(EstadoDeEntrega.fromValue(x.estado()));
            entrega.setFechaProgramada(x.fechaProgramada());
            entrega.setFechaEntrega(x.fechaEntrega());
            entrega.setBruto(dinero(x.bruto(), x.moneda()));
            entrega.setTotalDeducciones(dinero(x.totalDeducciones(), x.moneda()));
            entrega.setNeto(dinero(x.neto(), x.moneda()));
            entrega.setMoneda(MiCobroEntrega.MonedaEnum.fromValue(x.moneda()));
            // Solo si la entrega sigue AUTORIZADA (una anulada, revertida o bloqueada ya no se reenvia) y lo rechazado
            // es
            // la cuenta que se muestra: quien ya la cambio no tiene nada que corregir.
            entrega.setEnvioRechazado("AUTORIZADA".equals(x.estado())
                    && c.cuenta().map(m -> m.id().equals(x.cuentaRechazada())).orElse(false));
            entrega.setDeducciones(c.deducciones().stream()
                    .map(d -> {
                        var linea = new LineaDeDeduccion();
                        linea.setTipo(d.tipo());
                        linea.setDescripcion(d.descripcion());
                        linea.setMonto(dinero(d.monto(), x.moneda()));
                        linea.setEsObligatoria(d.esObligatoria());
                        linea.setReferenciaOrigenId(d.referenciaOrigenId());
                        return linea;
                    })
                    .toList());
            salida.setEntrega(entrega);
        });
        return salida;
    }

    /** R4-17 · lo que devuelve el refondeo: el fondeo como quedo (o como estaba, si es el reintento de la misma clave). */
    static bo.aportaya.entregas.web.generado.modelo.SalidaFondeoDelPozo refondeo(
            bo.aportaya.entregas.aplicacion.RegistroDelFondeo.Salida salida) {
        var c = salida.cifras();
        var respuesta = new bo.aportaya.entregas.web.generado.modelo.SalidaFondeoDelPozo();
        respuesta.setEntregaId(salida.entregaId());
        respuesta.setFondeoId(salida.fondeoId());
        respuesta.setEstado(bo.aportaya.entregas.web.generado.modelo.SalidaFondeoDelPozo.EstadoEnum.fromValue(
                salida.estadoDelFondeo()));
        respuesta.setPozo(dinero(c.pozo()));
        respuesta.setConfirmado(dinero(c.confirmado()));
        respuesta.setCubiertoMutual(dinero(c.cubiertoMutual()));
        respuesta.setPendiente(dinero(c.pendiente()));
        respuesta.setEsNuevo(false);
        return respuesta;
    }

    /** CU-18 · que cuenta se va a confirmar y con que ligadura. */
    static CuentaPorConfirmar porConfirmar(CuentaDestinoConfirmada.PorConfirmar acto) {
        var ligadura = new LigaduraDeCuentaDestino();
        ligadura.setCuentaBilleteraId(acto.ligadura().usuarioId());
        ligadura.setInstrumentoDestinoId(acto.ligadura().destinoId());
        ligadura.setMonto(LigaduraDeCuenta.MONTO);
        ligadura.setMoneda(acto.ligadura().moneda());
        ligadura.setClaveIdempotencia(acto.ligadura().clave());
        var respuesta = new CuentaPorConfirmar();
        respuesta.setNumeroEnmascarado(acto.numeroEnmascarado());
        respuesta.setEntidadFinanciera(acto.entidad());
        respuesta.setHayQueConfirmar(acto.hayQueConfirmar());
        respuesta.setProposito(LigaduraDeCuenta.PROPOSITO);
        respuesta.setLigadura(ligadura);
        return respuesta;
    }
}
