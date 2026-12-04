package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.CU13PagarAlAliado;
import bo.aportaya.nucleofinanciero.aplicacion.CU13PagarAlAliado.SalidaPago;
import bo.aportaya.nucleofinanciero.aplicacion.CU13RetenerSaldo;
import bo.aportaya.nucleofinanciero.aplicacion.CU13RetenerSaldo.EntradaRetencion;
import bo.aportaya.nucleofinanciero.dominio.puertos.CotizadorDeComision;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentasDeSistemaRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera;
import bo.aportaya.nucleofinanciero.infraestructura.RegistroDeIdempotencia;
import bo.aportaya.nucleofinanciero.infraestructura.RetencionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-13 / CU-139 · pagar al aliado la compra de la tienda (CORR-C H5.S1.M2 y la parte de nucleo de H5.S1.M3), contra
 * Postgres real. {@code tarifas} es un DOBLE del contrato {@code CotizadorDeComision.costoDe} (regla 65) en tres
 * niveles: correcto (gratuita = 0), limite (comision que no divide exacto; comision = precio) e invalido (no responde).
 * Las salidas «ASIENTO |», «CUADRE |», «IDEMPOTENCIA |» y «EVENTO |» son la evidencia 91.6.
 */
class CU13PagoAlAliadoTest extends BaseDeInversiones {

    /** El doble de tarifas: lo que «responde» en esta prueba. Vacio = no respondio. */
    private static final AtomicReference<Optional<Dinero>> TARIFA = new AtomicReference<>();

    private static final CotizadorDeComision TARIFAS_DOBLE = (hecho, ref, base, clave) -> TARIFA.get();

    private UUID usuario;
    private UUID cuenta;
    private UUID obligacion;
    private UUID ingresos;
    private UUID compra;
    private UUID retencion;
    private ContextoSesion publicidad;
    private CU13PagarAlAliado pagoCU;

    @BeforeEach
    void preparar() {
        TARIFA.set(Optional.of(Dinero.cero(Moneda.BOB)));
        usuario = fixtura.usuario();
        cuenta = fixtura.billetera(usuario, "ESTANDAR", new BigDecimal("500.00"));
        obligacion = sistemaFx.obligacionConAliados("BOB");
        ingresos = sistemaFx.ingresosDePlataforma("BOB");
        compra = UUID.randomUUID();
        retencion = retenerCompraAAliado("120.00", compra, Optional.empty());
        publicidad = comoServicio("SERVICIO_PUBLICIDAD");
        pagoCU = pagoCon(Reloj.delSistema());
    }

    private CU13PagarAlAliado pagoCon(Reloj reloj) {
        return new CU13PagarAlAliado(
                new Datos(dsl),
                new CuentaBilleteraRepositorio(),
                new RetencionRepositorio(),
                new CuentasDeSistemaRepositorio(),
                retencionCU,
                new LibroDeBilletera(),
                new bo.aportaya.nucleofinanciero.infraestructura.MovimientoBilleteraRepositorio(),
                TARIFAS_DOBLE,
                new Outbox("nucleo_financiero"),
                reloj);
    }

    /** La retencion tal como la pide publicidad con el token de la persona (motivo, referencia, 7 dias). */
    private UUID retenerCompraAAliado(String monto, UUID compraId, Optional<OffsetDateTime> expira) {
        return transaccion
                .execute(t -> retencionCU.retener(
                        new EntradaRetencion(
                                cuenta,
                                Dinero.de(monto, Moneda.BOB),
                                "COMPRA_A_ALIADO",
                                Optional.empty(),
                                Optional.of("COMPRA_A_ALIADO"),
                                Optional.of(compraId),
                                Optional.of(expira.orElse(
                                        OffsetDateTime.now(ZoneOffset.UTC).plusDays(7)))),
                        "ret-" + compraId,
                        contextoDe(usuario)))
                .retencionId();
    }

    private SalidaPago pagar(String clave, UUID retencionId, ContextoSesion quien) {
        return transaccion.execute(t -> pagoCU.pagar(retencionId, clave, quien));
    }

    private String codigo(Throwable e) {
        return ((ErrorDeNegocio) e).codigo().valor();
    }

    private int asientosDe(UUID retencionId) {
        return contar(
                "SELECT count(*)::int FROM nucleo_financiero.transaccion_billetera WHERE tipo='COMPRA_A_ALIADO' AND origen_id=?",
                retencionId);
    }

    @Test
    @DisplayName(
            "Dada una retención COMPRA_A_ALIADO de Bs 120 · Cuando publicidad paga al aliado con comisión 0 · Entonces un solo asiento cuadrado: debe la persona 120, haber la obligación con aliados 120")
    void unAsientoCuadrado() {
        BigDecimal obligacionAntes = sistemaFx.saldoDelLibro(obligacion);
        BigDecimal ingresosAntes = sistemaFx.saldoDelLibro(ingresos);

        SalidaPago salida = pagar("pago-1", retencion, publicidad);

        assertThat(salida.montoAlAliado().toString()).isEqualTo("120.00");
        assertThat(salida.comision().toString()).isEqualTo("0.00");
        BigDecimal[] sumas = sistemaFx.sumas(salida.transaccionId());
        assertThat(sumas[0]).isEqualByComparingTo(sumas[1]).isEqualByComparingTo("120.00");
        assertThat(contar(
                        "SELECT count(*)::int FROM nucleo_financiero.movimiento_billetera WHERE transaccion_id=?",
                        salida.transaccionId()))
                .as("comision 0: la linea de ingresos se omite")
                .isEqualTo(2);
        // Cuadre desde el mayor (regla 91.1.5): saldo de la persona, de la obligacion y de los ingresos.
        assertThat(sistemaFx.saldoDelLibro(cuenta)).isEqualByComparingTo("380.00");
        assertThat(sistemaFx.saldoDelLibro(obligacion).subtract(obligacionAntes))
                .isEqualByComparingTo("120.00");
        assertThat(sistemaFx.saldoDelLibro(ingresos).subtract(ingresosAntes)).isEqualByComparingTo("0.00");
        assertThat(contar(
                        "SELECT count(*)::int FROM nucleo_financiero.retencion_saldo WHERE id=? AND estado='EJECUTADA'",
                        retencion))
                .isEqualTo(1);
        sistemaFx.imprimir("pagarAlAliado 120.00 BOB comision 0", salida.transaccionId());
        System.out.println("CUADRE | persona=" + sistemaFx.saldoDelLibro(cuenta) + " (esperado 380.00: 500 - 120)"
                + " obligacion+=" + sistemaFx.saldoDelLibro(obligacion).subtract(obligacionAntes)
                + " (esperado 120.00) | consulta: SUM(CASE sentido WHEN 'CREDITO' THEN monto ELSE -monto END)"
                + " FROM movimiento_billetera WHERE cuenta_billetera_id = ?");
    }

    @Test
    @DisplayName(
            "límite: comisión de Bs 3,33 (un porcentaje que tarifas ya redondeó) → el aliado recibe 116,67 y el asiento cuadra en 120")
    void comisionQueNoDivideExacto() {
        TARIFA.set(Optional.of(Dinero.de("3.33", Moneda.BOB)));
        BigDecimal ingresosAntes = sistemaFx.saldoDelLibro(ingresos);

        SalidaPago salida = pagar("pago-r", retencion, publicidad);

        assertThat(salida.comision().toString()).isEqualTo("3.33");
        assertThat(salida.montoAlAliado().toString()).isEqualTo("116.67");
        BigDecimal[] sumas = sistemaFx.sumas(salida.transaccionId());
        assertThat(sumas[0]).isEqualByComparingTo(sumas[1]).isEqualByComparingTo("120.00");
        assertThat(sistemaFx.saldoDelLibro(ingresos).subtract(ingresosAntes)).isEqualByComparingTo("3.33");
        sistemaFx.imprimir("pagarAlAliado 120.00 BOB comision 3.33", salida.transaccionId());
    }

    @Test
    @DisplayName(
            "inválido: tarifas informa una comisión con más de 2 decimales → Dinero la rechaza al construirla; no hay residuo que absorber")
    void comisionConTresDecimales() {
        assertThatThrownBy(() -> Dinero.de(new BigDecimal("3.335"), Moneda.BOB)).isInstanceOf(RuntimeException.class);
    }

    @Test
    @DisplayName(
            "límite: comisión igual al precio → el aliado recibe 0 y la línea de obligación no puede ser 0: se rechaza antes de asentar")
    void comisionIgualAlPrecio() {
        TARIFA.set(Optional.of(Dinero.de("120.00", Moneda.BOB)));
        assertThatThrownBy(() -> pagar("pago-l", retencion, publicidad)).isInstanceOf(RuntimeException.class);
        assertThat(asientosDe(retencion)).isZero();
        assertThat(contar(
                        "SELECT count(*)::int FROM nucleo_financiero.retencion_saldo WHERE id=? AND estado='VIGENTE'",
                        retencion))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("inválido: tarifas no responde → AP-CU13-11, no se paga y la retención sigue VIGENTE (falla cerrado)")
    void tarifasCaido() {
        TARIFA.set(Optional.empty());
        assertThatThrownBy(() -> pagar("pago-t", retencion, publicidad))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU13-11"));
        assertThat(asientosDe(retencion)).isZero();
        // El disponible sigue siendo 500 - 120 retenidos: la plata sigue apartada, ni pagada ni devuelta.
        assertThat(sistemaFx.saldoDelLibro(cuenta)).isEqualByComparingTo("380.00");
        assertThat(estadoDe(retencion)).isEqualTo("VIGENTE");
    }

    @Test
    @DisplayName(
            "idempotencia: la misma clave dos veces y otra clave sobre la misma retención → la misma transacción, un solo asiento")
    void idempotencia() {
        SalidaPago una = pagar("pago-2", retencion, publicidad);
        SalidaPago otra = pagar("pago-2", retencion, publicidad);
        SalidaPago tercera = pagar("pago-2b", retencion, publicidad);

        assertThat(otra.transaccionId()).isEqualTo(una.transaccionId());
        assertThat(tercera.transaccionId()).isEqualTo(una.transaccionId());
        assertThat(otra.repetida()).isTrue();
        assertThat(otra.montoAlAliado()).isEqualTo(una.montoAlAliado());
        assertThat(asientosDe(retencion)).isEqualTo(1);
        assertThat(sistemaFx.saldoDelLibro(cuenta)).isEqualByComparingTo("380.00");
        System.out.println("IDEMPOTENCIA | pagarAlAliado x3 (2 claves) -> mismo transaccionId=" + una.transaccionId()
                + " asientos=" + asientosDe(retencion));
    }

    @Test
    @DisplayName(
            "autorización: un usuario final (aunque sea el titular) y otro servicio reciben AP-CU13-09; nada se mueve")
    void soloServicioDePublicidad() {
        for (ContextoSesion ajeno :
                List.of(contextoDe(usuario), contextoDe(fixtura.usuario()), comoServicio("SERVICIO_INVERSIONES"))) {
            assertThatThrownBy(() -> pagar("pago-x", retencion, ajeno))
                    .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU13-09"));
            assertThatThrownBy(() -> transaccion.execute(t -> {
                        pagoCU.marcarEjecucionPendiente(retencion, ajeno);
                        return null;
                    }))
                    .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU13-09"));
        }
        assertThat(asientosDe(retencion)).isZero();
    }

    @Test
    @DisplayName("motivo incompatible: una retención de inversión no se paga a un aliado (AP-CU13-05)")
    void motivoIncompatible() {
        UUID deInversion = retenerInversion(usuario, cuenta, "10.00", UUID.randomUUID());
        assertThatThrownBy(() -> pagar("pago-m", deInversion, publicidad))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU13-05"));
    }

    @Test
    @DisplayName(
            "reloj: una retención vencida SIN marca se libera y publica retencion_liberada con la compra; CON marca no vence y se paga")
    void vencimientoRespetaLaMarca() {
        UUID compraVencida = UUID.randomUUID();
        UUID vencida = retenerCompraAAliado("50.00", compraVencida, Optional.empty());
        UUID marcada = retencion;
        transaccion.execute(t -> {
            pagoCU.marcarEjecucionPendiente(marcada, publicidad);
            pagoCU.marcarEjecucionPendiente(marcada, publicidad); // idempotente
            return null;
        });

        // El reloj salta 8 dias: las dos ya pasaron su vencimiento de 7.
        Reloj adelantado = () -> Instant.now().plus(java.time.Duration.ofDays(8));
        CU13RetenerSaldo vencimiento = retencionConReloj(adelantado);
        int liberadas = transaccion.execute(t -> vencimiento.vencerCaducadas(ContextoSesion.deSistema(
                UUID.randomUUID(),
                new bo.aportaya.plataforma.dominio.Traza(UUID.randomUUID().toString()))));

        assertThat(liberadas).isGreaterThanOrEqualTo(1);
        assertThat(estadoDe(vencida)).isEqualTo("LIBERADA");
        assertThat(estadoDe(marcada)).as("con ejecucion_pendiente no vence").isEqualTo("VIGENTE");
        var evento = dsl.fetchOne(
                "SELECT payload::text FROM nucleo_financiero.evento_dominio WHERE tipo='nucleo_financiero.retencion_liberada' AND agregado_id=?",
                vencida);
        assertThat(evento).isNotNull();
        assertThat(evento.get(0, String.class))
                .contains("\"referenciaId\": \"" + compraVencida + "\"")
                .contains("COMPRA_A_ALIADO");
        System.out.println("EVENTO | retencion_liberada por vencimiento -> " + evento.get(0, String.class));

        SalidaPago pago = pagar("pago-v", marcada, publicidad);
        assertThat(sistemaFx.sumas(pago.transaccionId())[0]).isEqualByComparingTo("120.00");
    }

    @Test
    @DisplayName(
            "carrera: confirmar (marca + pago) contra el vencimiento en dos hilos → gana uno solo; nunca liberada Y pagada")
    void carreraPagoContraVencimiento() throws Exception {
        for (int vuelta = 0; vuelta < 5; vuelta++) {
            UUID r = retenerCompraAAliado("10.00", UUID.randomUUID(), Optional.empty());
            Reloj adelantado = () -> Instant.now().plus(java.time.Duration.ofDays(8));
            CU13RetenerSaldo vencimiento = retencionConReloj(adelantado);
            var listo = new CountDownLatch(1);
            var hilos = Executors.newFixedThreadPool(2);
            List<Callable<String>> tareas = new ArrayList<>();
            tareas.add(() -> {
                listo.await();
                try {
                    transaccion.execute(t -> {
                        pagoCU.marcarEjecucionPendiente(r, publicidad);
                        return null;
                    });
                    pagar("carrera-" + r, r, publicidad);
                    return "PAGADA";
                } catch (ErrorDeNegocio e) {
                    return codigo(e);
                }
            });
            tareas.add(() -> {
                listo.await();
                transaccion.execute(t -> vencimiento.vencerCaducadas(ContextoSesion.deSistema(
                        UUID.randomUUID(),
                        new bo.aportaya.plataforma.dominio.Traza(
                                UUID.randomUUID().toString()))));
                return "VENCIO";
            });
            var futuros = tareas.stream().map(hilos::submit).toList();
            listo.countDown();
            String pago = futuros.get(0).get();
            futuros.get(1).get();
            hilos.shutdown();

            String estado = estadoDe(r);
            int asientos = asientosDe(r);
            if ("PAGADA".equals(pago)) {
                assertThat(estado).isEqualTo("EJECUTADA");
                assertThat(asientos).isEqualTo(1);
            } else {
                assertThat(pago).isEqualTo("AP-CU13-03");
                assertThat(estado).isEqualTo("LIBERADA");
                assertThat(asientos).isZero();
            }
            System.out.println(
                    "CARRERA | vuelta " + vuelta + " pago=" + pago + " retencion=" + estado + " asientos=" + asientos);
        }
    }

    private String estadoDe(UUID retencionId) {
        return dsl.fetchOne("SELECT estado FROM nucleo_financiero.retencion_saldo WHERE id=?", retencionId)
                .get(0, String.class);
    }

    private static CU13RetenerSaldo retencionConReloj(Reloj reloj) {
        return new CU13RetenerSaldo(
                new Datos(dsl),
                new CuentaBilleteraRepositorio(),
                new RetencionRepositorio(),
                new Outbox("nucleo_financiero"),
                reloj,
                new RegistroDeIdempotencia());
    }
}
