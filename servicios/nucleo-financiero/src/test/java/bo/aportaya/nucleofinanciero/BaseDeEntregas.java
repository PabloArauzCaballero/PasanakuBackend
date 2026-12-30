package bo.aportaya.nucleofinanciero;

import bo.aportaya.nucleofinanciero.aplicacion.AsentarConBilletera;
import bo.aportaya.nucleofinanciero.aplicacion.BilleterasDelHecho;
import bo.aportaya.nucleofinanciero.aplicacion.CU24RegistrarAsiento;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeAsientos;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeAsientos.EventoRecibido;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeReembolsos;
import bo.aportaya.nucleofinanciero.aplicacion.ReembolsoEjecutado;
import bo.aportaya.nucleofinanciero.aplicacion.ReversarConBilletera;
import bo.aportaya.nucleofinanciero.dominio.HechoConBilletera;
import bo.aportaya.nucleofinanciero.dominio.puertos.CuentasLogicas;
import bo.aportaya.nucleofinanciero.infraestructura.AporteAplicadoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.AsientoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.AsientosSinBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaContableRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.DestinoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera.Pata;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera.Vinculos;
import bo.aportaya.nucleofinanciero.infraestructura.ReversoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.SufijoUnico;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;

/** El armado de las pruebas de la entrega: el consumo, el evento con la forma que emite {@code entregas} y el rol real. */
abstract class BaseDeEntregas extends BaseDeAportes {

    protected static final ObjectMapper JSON = new ObjectMapper();
    protected static AsentarConBilletera entregas;
    protected static ReversarConBilletera devueltas;
    protected static ConsumoDeAsientos soloAsiento;
    protected static ConsumoDeReembolsos reembolsos;

    @BeforeAll
    static void armarEntregas() {
        String s = SufijoUnico.nuevo();
        contable.cuentaDeMovimiento("CU.BOB." + s, "ACTIVO", "DEUDORA", "BOB");
        contable.cuentaDeMovimiento("FG.BOB." + s, "PASIVO", "ACREEDORA", "BOB");
        MAPEO.put("POZO_GRUPO.BOB", MAPEO.get("SALDO_GRUPOS.BOB")); // la misma cuenta, como en application.yml
        MAPEO.put("DESEMBOLSO_CONFIRMADO.BOB", "CU.BOB." + s);
        MAPEO.put("FONDO_DE_GARANTIA.BOB", "FG.BOB." + s);
        // Los nombres con que garantia propone lo suyo: las mismas cuentas, y la deuda del moroso con el fondo.
        contable.cuentaDeMovimiento("CC.BOB." + s, "ACTIVO", "DEUDORA", "BOB");
        MAPEO.put("POZO_DEL_GRUPO.BOB", MAPEO.get("POZO_GRUPO.BOB"));
        MAPEO.put("FONDO_DEL_GRUPO.BOB", MAPEO.get("FONDO_DE_GARANTIA.BOB"));
        MAPEO.put("CUENTA_POR_COBRAR_AL_MOROSO.BOB", "CC.BOB." + s);
        CuentasLogicas logicas = (l, m) -> Optional.ofNullable(MAPEO.get(l + "." + m.name()));
        var registrar = new CU24RegistrarAsiento(
                new CuentaContableRepositorio(),
                new AsientoRepositorio(),
                new Outbox("nucleo_financiero"),
                Reloj.delSistema());
        soloAsiento = new ConsumoDeAsientos(
                new Datos(dsl), registrar, new AsientoRepositorio(), new CuentaContableRepositorio(), logicas);
        var billeteras = new BilleterasDelHecho(
                new CuentaBilleteraRepositorio(),
                new DestinoRepositorio(),
                new CuentaContableRepositorio(),
                logicas,
                new Outbox("nucleo_financiero"),
                Reloj.delSistema(),
                puente);
        devueltas = new ReversarConBilletera(
                new Datos(dsl),
                soloAsiento,
                new AsientoRepositorio(),
                new CuentaBilleteraRepositorio(),
                billeteras,
                new AsientosSinBilleteraRepositorio(),
                new ReversoRepositorio(),
                libroReal,
                Reloj.delSistema());
        entregas = new AsentarConBilletera(
                new Datos(dsl),
                soloAsiento,
                new AsientoRepositorio(),
                new CuentaBilleteraRepositorio(),
                billeteras,
                new AsientosSinBilleteraRepositorio(),
                libroReal,
                Reloj.delSistema());
        reembolsos = new ConsumoDeReembolsos(
                new Datos(dsl),
                new CuentaBilleteraRepositorio(),
                libroReal,
                new AporteAplicadoRepositorio(),
                registrar,
                new AsientoRepositorio(),
                new CuentaContableRepositorio(),
                ReversosDePrueba.destinoDelReembolso(),
                new Outbox("nucleo_financiero"),
                Reloj.delSistema());
    }

    protected static EventoRecibido entrega(UUID entregaId, UUID grupo, String neto, String alFondo) {
        BigDecimal bolsa = new BigDecimal(neto).add(new BigDecimal(alFondo));
        var carga = JSON.createObjectNode().put("entregaId", entregaId.toString());
        if (grupo != null) {
            carga.put("grupoId", grupo.toString());
        }
        var partidas = carga.putObject("asiento")
                .put("origenTipo", "ENTREGA")
                .put("origenId", entregaId.toString())
                .putArray("partidas");
        partida(partidas.addObject(), "POZO_GRUPO", bolsa.toPlainString(), "0.00");
        partida(partidas.addObject(), "DESEMBOLSO_CONFIRMADO", "0.00", neto);
        if (new BigDecimal(alFondo).signum() > 0) {
            partida(partidas.addObject(), "FONDO_DE_GARANTIA", "0.00", alFondo);
        }
        return new EventoRecibido(UUID.randomUUID(), HechoConBilletera.ENTREGA.evento(), UUID.randomUUID(), carga);
    }

    protected static EventoRecibido pago(UUID entrega, UUID grupo, int numero, String neto, String alFondo) {
        var evento = entrega(entrega, grupo, neto, alFondo);
        ((com.fasterxml.jackson.databind.node.ObjectNode) evento.carga()).put("numeroDePago", numero);
        return evento;
    }

    /** Las partidas del pago con debe y haber intercambiados, como {@code AsientoDeEntrega.inverso()} de entregas. */
    protected static EventoRecibido devolucion(UUID entrega, UUID grupo, int numero, String neto, String alFondo) {
        com.fasterxml.jackson.databind.node.ObjectNode carga =
                pago(entrega, grupo, numero, neto, alFondo).carga().deepCopy();
        carga.at("/asiento/partidas").forEach(p -> {
            String debe = p.get("debe").asText();
            ((com.fasterxml.jackson.databind.node.ObjectNode) p)
                    .put("debe", p.get("haber").asText())
                    .put("haber", debe);
        });
        return new EventoRecibido(UUID.randomUUID(), ReversarConBilletera.EVENTO, UUID.randomUUID(), carga);
    }

    protected static AsentarConBilletera.Salida devolver(EventoRecibido e) {
        return conRolReal(() -> devueltas.procesar(e));
    }

    protected static void partida(
            com.fasterxml.jackson.databind.node.ObjectNode p, String cuenta, String debe, String haber) {
        p.put("cuenta", cuenta).put("debe", debe).put("haber", haber).put("moneda", "BOB");
    }

    /** Con {@code svc_nucleo_financiero} y sus politicas de fila, no con el dueño de la base. */
    protected static <T> T conRolReal(java.util.function.Supplier<T> accion) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_nucleo_financiero");
            return accion.get();
        });
    }

    protected static AsentarConBilletera.Salida entregar(EventoRecibido e) {
        return conRolReal(() -> entregas.procesar(e));
    }

    protected static java.util.List<UUID> sinBilletera(HechoConBilletera hecho) {
        return conRolReal(() -> entregas.sinBilletera(hecho, 0, 10_000)).stream()
                .map(p -> p.asientoId())
                .toList();
    }

    /** {@code AsientosDeLaCobertura.comoCarga} de garantia: el fondo pone la cuota y nace la deuda del moroso. */
    protected static EventoRecibido cobertura(UUID coberturaId, UUID grupo, String monto) {
        var carga = JSON.createObjectNode().put("grupoId", grupo.toString());
        var partidas = carga.putObject("asiento")
                .put("origenTipo", "COBERTURA")
                .put("origenId", coberturaId.toString())
                .putArray("partidas");
        partida(partidas.addObject(), "FONDO_DEL_GRUPO", monto, "0.00");
        partida(partidas.addObject(), "POZO_DEL_GRUPO", "0.00", monto);
        partida(partidas.addObject(), "CUENTA_POR_COBRAR_AL_MOROSO", monto, "0.00");
        partida(partidas.addObject(), "FONDO_DEL_GRUPO", "0.00", monto);
        return new EventoRecibido(UUID.randomUUID(), HechoConBilletera.COBERTURA.evento(), UUID.randomUUID(), carga);
    }

    /** Un recargo por mora cobrado: es como entra plata a la billetera del fondo de ese grupo. */
    protected void alFondo(Aporte a, String monto) {
        procesar(new bo.aportaya.nucleofinanciero.aplicacion.AporteCobrado(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                a.obligacion(),
                a.grupo(),
                a.usuario(),
                Dinero.de(monto, Moneda.BOB),
                "BILLETERA_MOVIL",
                Optional.of("RECARGO_MORA")));
    }

    protected BigDecimal saldoDelFondo(UUID grupo) {
        return saldoDelLibro(new DestinoRepositorio()
                .cuentaDelFondoDelGrupoEn(dsl, grupo, "BOB")
                .orElseThrow());
    }

    protected Aporte conPozo(String cuota) {
        var a = aporte("1000.00");
        procesar(cobrado(a, cuota));
        return a;
    }

    protected int asientosDe(UUID entregaId) {
        return contar("SELECT count(*) FROM nucleo_financiero.asiento_contable WHERE origen_id = ?", entregaId);
    }

    protected static ReembolsoEjecutado reembolso(
            bo.aportaya.nucleofinanciero.aplicacion.AporteCobrado cobro, String monto) {
        return new ReembolsoEjecutado(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                cobro.pagoId(),
                cobro.obligacionId(),
                cobro.grupoId(),
                Dinero.de(monto, Moneda.BOB),
                cobro.canal());
    }

    /** Lo que hacia el codigo anterior: el asiento, y la billetera sin tocar. */
    protected static UUID soloAsentar(EventoRecibido evento) {
        return transaccion
                .execute(t -> soloAsiento.procesar(evento))
                .asientoId()
                .orElseThrow();
    }

    /** El asiento y su movimiento como los guardaba el codigo anterior: con la clave del origen, no la del asiento. */
    protected static UUID movidaConLaClaveVieja(
            HechoConBilletera hecho, EventoRecibido evento, UUID origen, UUID sale, UUID entra, String monto) {
        UUID asiento = soloAsentar(evento);
        Dinero importe = Dinero.de(monto, Moneda.BOB);
        return conRolReal(() -> libroReal.registrarVinculada(
                dsl,
                UUID.randomUUID(),
                hecho.tipoDeTransaccion(),
                hecho.origenDeTransaccion(),
                origen,
                "API",
                importe,
                hecho.prefijoDeClave() + origen,
                Optional.empty(),
                java.util.List.of(
                        Pata.debito(sale, importe, "clave vieja"), Pata.credito(entra, importe, "clave vieja")),
                new Vinculos(
                        Optional.of(
                                UUID.fromString(evento.carga().get("grupoId").asText())),
                        Optional.of(asiento)),
                java.time.OffsetDateTime.now(java.time.ZoneOffset.UTC)));
    }

    protected int movimientosDe(HechoConBilletera hecho, UUID origen) {
        return contar(
                "SELECT count(*) FROM nucleo_financiero.transaccion_billetera WHERE tipo = ? AND origen_id = ?",
                hecho.tipoDeTransaccion(),
                origen);
    }

    /** El mismo caso de uso, con la transaccion que en produccion abre Spring. */
    protected static AsentarConBilletera enTransaccion() {
        var fabrica = new org.springframework.aop.framework.ProxyFactory(entregas);
        fabrica.setProxyTargetClass(true);
        fabrica.addAdvice((org.aopalliance.intercept.MethodInterceptor) llamada -> conRolReal(() -> {
            try {
                return llamada.proceed();
            } catch (RuntimeException e) {
                throw e;
            } catch (Throwable e) {
                throw new IllegalStateException(e);
            }
        }));
        return (AsentarConBilletera) fabrica.getProxy();
    }
}
