package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.CU11RetirarSaldo;
import bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion.EntradaReverso;
import bo.aportaya.nucleofinanciero.aplicacion.CU40EvaluarLimites;
import bo.aportaya.nucleofinanciero.aplicacion.PonerAlDiaElCupoDeRetiros;
import bo.aportaya.nucleofinanciero.infraestructura.ConsumoDeRetirosRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera;
import bo.aportaya.nucleofinanciero.infraestructura.LimiteRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.MonitoreoDeRetirosPorMonto;
import bo.aportaya.nucleofinanciero.infraestructura.OrdenRetiroRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 119 · en que dia y mes se usa el cupo de retiro, y como vuelve. Con el reloj en la mano. */
class CU11CupoDelRetiroVuelveTest extends BaseDeBilletera {

    private static final LocalDate ULTIMO =
            Reloj.delSistema().hoy().withDayOfMonth(1).plusMonths(1).minusDays(1);
    private static final LocalDate PRIMERO = ULTIMO.plusDays(1);

    private final ContextoSesion sistema = ContextoSesion.deSistema(
            UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
    private Instant ahora = alas(ULTIMO, "12:00");
    private EscenarioDeRetiro ana;
    private CU11RetirarSaldo retiros;

    @BeforeEach
    void topes() {
        fixtura.tipoDeCambioDeHoy();
        custodia.cumpleEncaje();
        fixtura.limite("RETIRO", "ESTANDAR", "DIA", new BigDecimal("1000.00"), 3);
        fixtura.limite("RETIRO", "ESTANDAR", "MES", new BigDecimal("2500.00"), null);
        ana = EscenarioDeRetiro.nuevo("9000.00");
        retiros = new CU11RetirarSaldo(
                new Datos(dsl),
                new CuentaBilleteraRepositorio(),
                new OrdenRetiroRepositorio(),
                retencionCU,
                new CU40EvaluarLimites(
                        new Datos(dsl),
                        new CuentaBilleteraRepositorio(),
                        new LimiteRepositorio(),
                        new Outbox("nucleo_financiero"),
                        () -> ahora),
                new LibroDeBilletera(),
                new Outbox("nucleo_financiero"),
                () -> ahora,
                puente,
                proveedorDeRetiro,
                metricas,
                new MonitoreoDeRetirosPorMonto(),
                FixturaDeEspejo.actual().salida());
    }

    @AfterEach
    void limpiar() {
        fixtura.limpiarBilleteras();
    }

    private static Instant alas(LocalDate dia, String hora) {
        return dia.atTime(LocalTime.parse(hora)).atZone(Reloj.ZONA).toInstant();
    }

    private UUID pedir(String monto) {
        return transaccion
                .execute(t -> retiros.solicitar(ana.pedido(UUID.randomUUID().toString(), monto, "0.00"), ana.ctx()))
                .ordenRetiroId();
    }

    private void noEntra(String monto, String codigo) {
        assertThatThrownBy(() -> pedir(monto))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(
                        e -> assertThat(((ErrorDeNegocio) e).codigo().valor()).isEqualTo(codigo));
    }

    private void rechazar(UUID orden) {
        transaccion.execute(t -> retiros.rechazar(orden, "El banco no lo acepto", sistema));
    }

    /** Lo escrito en consumo_limite para la ventana de ese dia: «monto en cantidad». */
    private String anotado(String ventana, LocalDate dia) {
        return dslFixtura
                .fetchOptional(
                        """
                        SELECT c.monto_acumulado::numeric(16,2) || ' en ' || c.cantidad_acumulada
                          FROM nucleo_financiero.consumo_limite c
                          JOIN catalogo.limite_operativo_billetera l ON l.id = c.limite_id
                         WHERE c.cuenta_billetera_id = ? AND l.ventana = ?
                           AND ?::timestamptz BETWEEN c.ventana_inicio AND c.ventana_fin
                        """,
                        ana.cuenta(),
                        ventana,
                        java.sql.Timestamp.from(alas(dia, "12:00")))
                .map(f -> f.get(0, String.class))
                .orElse("nada");
    }

    @Test
    @DisplayName("cuadre · el dia es el de La Paz: a las 20:00 sigue siendo el mismo; a medianoche empieza otro")
    void medianocheEnLaPaz() {
        ahora = alas(ULTIMO, "19:59:59");
        pedir("600.00");
        ahora = alas(ULTIMO, "20:00:00");
        noEntra("600.00", "AP-CU40-02");
        ahora = alas(ULTIMO, "23:59:59.999999");
        noEntra("400.01", "AP-CU40-02");
        pedir("400.00");
        ahora = alas(PRIMERO, "00:00");
        pedir("1000.00");

        assertThat(anotado("DIA", ULTIMO)).isEqualTo("1000.00 en 2");
        assertThat(anotado("DIA", PRIMERO)).isEqualTo("1000.00 en 1");
    }

    @Test
    @DisplayName("rechaza · el tope del mes frena aunque el del dia alcance, y el dia 1 en La Paz empieza de nuevo")
    void finDeMesEnLaPaz() {
        ahora = alas(ULTIMO.minusDays(2), "10:00");
        pedir("1000.00");
        ahora = alas(ULTIMO.minusDays(1), "10:00");
        pedir("1000.00");
        ahora = alas(ULTIMO, "23:59:59.999999");
        noEntra("500.01", "AP-CU40-02");
        pedir("500.00");
        ahora = alas(PRIMERO, "00:00");
        pedir("1000.00");

        assertThat(anotado("MES", ULTIMO)).isEqualTo("2500.00 en 3");
        assertThat(anotado("MES", PRIMERO)).isEqualTo("1000.00 en 1");
    }

    @Test
    @DisplayName(
            "rechaza · un tope cargado de noche (rige desde la fecha de la base, UTC) frena desde ese momento, no desde manana")
    void topeCargadoDeNoche() {
        dslFixtura.execute(
                "UPDATE catalogo.limite_operativo_billetera SET vigente_desde = ?::date WHERE concepto = 'RETIRO'",
                PRIMERO);
        ahora = alas(ULTIMO, "21:00");
        pedir("600.00");
        noEntra("600.00", "AP-CU40-02");
    }

    @Test
    @DisplayName("rechaza · la cantidad de retiros del dia tambien frena (AP-CU40-03)")
    void cantidad() {
        for (int i = 0; i < 3; i++) {
            pedir("1.00");
        }
        noEntra("1.00", "AP-CU40-03");
    }

    @Test
    @DisplayName("compensa · un retiro rechazado devuelve su cupo una sola vez, aunque el rechazo llegue dos veces")
    void elRechazoDevuelveUnaVez() {
        pedir("400.00");
        UUID orden = pedir("600.00");
        noEntra("600.00", "AP-CU40-02");

        rechazar(orden);
        assertThatThrownBy(() -> rechazar(orden)).isInstanceOf(ErrorDeNegocio.class);

        assertThat(anotado("DIA", ULTIMO)).isEqualTo("400.00 en 1");
        noEntra("600.01", "AP-CU40-02");
        pedir("600.00");
    }

    @Test
    @DisplayName("compensa · pedido el ultimo dia del mes y rechazado el 1: baja el mes viejo, no el nuevo")
    void vuelveASuVentana() {
        UUID orden = pedir("1000.00");
        ahora = alas(PRIMERO, "09:00");
        pedir("300.00");

        rechazar(orden);

        assertThat(anotado("MES", ULTIMO)).isEqualTo("0.00 en 0");
        assertThat(anotado("MES", PRIMERO)).isEqualTo("300.00 en 1");
        noEntra("700.01", "AP-CU40-02");
    }

    @Test
    @DisplayName("compensa · un retiro pagado sigue ocupando el cupo; si se reversa, lo devuelve")
    void elReversoDevuelve() {
        UUID orden = pedir("1000.00");
        transaccion.execute(t -> retiros.instruirPago(orden, sistema));
        var pago = transaccion.execute(t -> retiros.confirmarPago(orden, sistema));
        noEntra("0.01", "AP-CU40-02");
        assertThatThrownBy(() -> rechazar(orden)).isInstanceOf(ErrorDeNegocio.class);
        noEntra("0.01", "AP-CU40-02");

        var solicitud = transaccion.execute(t -> reversoCU.solicitar(
                new EntradaReverso(
                        "rev-" + orden,
                        pago.transaccionId(),
                        "ERROR_OPERATIVO",
                        "El banco devolvio el importe a la cuenta de custodia"),
                reversoCU.porComprobar(pago.transaccionId(), contextoDe(fixtura.usuario())),
                contextoDe(fixtura.usuario())));
        transaccion.execute(t -> reversoCU.autorizar(
                solicitud.solicitudId(),
                reversoCU.porComprobar(pago.transaccionId(), contextoDe(fixtura.usuario())),
                contextoDe(fixtura.usuario())));

        assertThat(anotado("DIA", ULTIMO)).isEqualTo("0.00 en 0");
        assertThat(anotado("MES", ULTIMO)).isEqualTo("0.00 en 0");
        pedir("1000.00");
    }

    @Test
    @DisplayName("cuadre · un retiro pedido justo a las 00:00:00 cuenta en el dia que empieza y no en el que termina")
    void justoAMedianoche() {
        ahora = alas(ULTIMO.minusDays(1), "10:00");
        UUID deAyer = pedir("300.00");
        ahora = alas(ULTIMO, "00:00:00");
        pedir("200.00");

        rechazar(deAyer);

        assertThat(anotado("DIA", ULTIMO.minusDays(1))).isEqualTo("0.00 en 0");
        assertThat(anotado("DIA", ULTIMO)).isEqualTo("200.00 en 1");
        assertThat(anotado("MES", ULTIMO)).isEqualTo("200.00 en 1");
    }

    @Test
    @DisplayName(
            "reintento · los retiros de antes del despliegue cuentan, su rechazo no deja negativo y la puesta al dia da igual dos veces")
    void despliegue() {
        UUID vieja = pedir("700.00");
        pedir("200.00");
        dslFixtura.execute("DELETE FROM nucleo_financiero.consumo_limite WHERE cuenta_billetera_id = ?", ana.cuenta());
        noEntra("100.01", "AP-CU40-02");

        var puesta = new PonerAlDiaElCupoDeRetiros(
                new Datos(dsl), new CuentaBilleteraRepositorio(), new ConsumoDeRetirosRepositorio(), () -> ahora);
        for (int i = 0; i < 2; i++) {
            assertThat(ponerAlDia(puesta)).isPositive();
            assertThat(anotado("DIA", ULTIMO)).isEqualTo("900.00 en 2");
        }

        dslFixtura.execute("DELETE FROM nucleo_financiero.consumo_limite WHERE cuenta_billetera_id = ?", ana.cuenta());
        rechazar(vieja);
        assertThat(anotado("DIA", ULTIMO)).isEqualTo("200.00 en 1");
    }

    private int ponerAlDia(PonerAlDiaElCupoDeRetiros puesta) {
        int total = 0;
        Optional<UUID> desde = Optional.empty();
        do {
            Optional<UUID> despuesDe = desde;
            var tramo = transaccion.execute(t -> puesta.tramo(despuesDe, 1, sistema));
            total += tramo.cuentas();
            desde = tramo.ultima();
        } while (desde.isPresent());
        return total;
    }
}
