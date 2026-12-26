package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import bo.aportaya.nucleofinanciero.aplicacion.AporteCobrado;
import bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion.EntradaReverso;
import bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion.SalidaReverso;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeReembolsos.Resultado;
import bo.aportaya.nucleofinanciero.aplicacion.ReembolsoEjecutado;
import bo.aportaya.nucleofinanciero.aplicacion.ReversaDirecta;
import bo.aportaya.nucleofinanciero.aplicacion.ReversosPendientes;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.DevolucionRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.PagosSinReversaDirectaRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.ReversoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.ReversosPendientesRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * R-BIL-51 · lo devuelto de un movimiento, por todas las vias juntas, nunca supera su importe. Cada par de vias en los dos ordenes y a
 * la vez; los que pasan por el cierre del grupo estan en {@link CU215UnaSolaDevolucionTest}.
 */
class CU14UnaSolaDevolucionTest extends BaseDeReparto {

    /** Una cuota de Bs 100 en un grupo que sigue, y lo que esa persona tenia despues de pagarla. */
    private record Cuota(Aporte quien, AporteCobrado pago, UUID transaccion, BigDecimal antes) {}

    private Cuota cuota() {
        var quien = aporte("1000.00");
        procesar(cobrado(companero(quien), "100.00")); // plata de otra persona, para que se note si se usa
        var pago = cobrado(quien, "100.00");
        procesar(pago);
        return new Cuota(quien, pago, porClave("aporte-cobrado:" + pago.pagoId()), saldoDelLibro(quien.billetera()));
    }

    private static UUID porClave(String clave) {
        return (UUID) dslFixtura.fetchValue(
                "SELECT id FROM nucleo_financiero.transaccion_billetera WHERE clave_idempotencia = ?", clave);
    }

    private static UUID transaccionDe(ReembolsoEjecutado r) {
        return porClave("reembolso-ejecutado:" + r.reembolsoId());
    }

    private BigDecimal volvio(Cuota c) {
        return saldoDelLibro(c.quien().billetera()).subtract(c.antes());
    }

    private static Resultado reembolsar(ReembolsoEjecutado r) {
        return conRolReal(() -> reembolsos.procesar(r)).resultado();
    }

    private UUID pedir(UUID transaccion) {
        return conRolReal(() -> reversoCU.solicitar(
                        new EntradaReverso(
                                UUID.randomUUID().toString(),
                                transaccion,
                                "ERROR_OPERATIVO",
                                "se cobro por error a quien no correspondia"),
                        reversoCU.porComprobar(transaccion, operadorDe(fixtura.usuario())),
                        operadorDe(fixtura.usuario())))
                .solicitudId();
    }

    private ReversosPendientes.Fila enLaLista(UUID solicitud) {
        var lista = new ReversosPendientes(
                new Datos(dsl),
                new ReversosPendientesRepositorio(),
                new ReversaDirecta(new Datos(dsl), new PagosSinReversaDirectaRepositorio(), false, false),
                new ReversoRepositorio(),
                new CuentaBilleteraRepositorio(),
                new DevolucionRepositorio());
        return conRolReal(() -> lista.listar(Optional.empty(), Optional.empty(), 100, operadorDe(fixtura.usuario())))
                .items()
                .stream()
                .filter(f -> f.pendiente().solicitudId().equals(solicitud))
                .findFirst()
                .orElseThrow();
    }

    private SalidaReverso autorizar(UUID solicitud) {
        return conRolReal(() -> reversoCU.autorizar(
                solicitud,
                reversoCU.porComprobar(
                        reversoCU
                                .verSolicitud(solicitud, operadorDe(fixtura.usuario()))
                                .transaccionOriginalId(),
                        operadorDe(fixtura.usuario())),
                operadorDe(fixtura.usuario())));
    }

    private SalidaReverso reversar(UUID transaccion) {
        return autorizar(pedir(transaccion));
    }

    private static void rechazaPorDevuelta(org.assertj.core.api.ThrowableAssert.ThrowingCallable intento) {
        var rechazo = catchThrowableOfType(ErrorDeNegocio.class, intento);
        assertThat(rechazo.codigo().toString()).isEqualTo("AP-CU14-01");
        assertThat(rechazo).hasMessageContaining("ya se devolvio");
    }

    @ParameterizedTest
    @ValueSource(strings = {"100.00", "40.00"})
    @DisplayName(
            "Dada una cuota ya reembolsada, entera o en parte · Cuando se pide o se autoriza su reverso · Entonces se rechaza con AP-CU14-01 y no vuelve más de lo que se movió")
    void reembolsoYDespuesReverso(String monto) {
        var c = cuota();
        assertThat(reembolsar(reembolso(c.pago(), monto))).isEqualTo(Resultado.APLICADO);
        rechazaPorDevuelta(() -> pedir(c.transaccion()));
        assertThat(volvio(c)).isEqualByComparingTo(monto);

        var otra = cuota();
        UUID pedida = pedir(otra.transaccion());
        assertThat(enLaLista(pedida).impedimento()).isEmpty();
        assertThat(reembolsar(reembolso(otra.pago(), monto))).isEqualTo(Resultado.APLICADO);
        // La lista lo dice antes de que alguien lo intente, con las cifras del mismo calculo.
        assertThat(enLaLista(pedida).impedimento()).contains(ReversosPendientes.Impedimento.YA_DEVUELTA);
        assertThat(enLaLista(pedida).yaDevuelto()).hasToString(monto);
        rechazaPorDevuelta(() -> autorizar(pedida));
        assertThat(volvio(otra)).isEqualByComparingTo(monto);
    }

    @Test
    @DisplayName("rechaza: después del reverso de una cuota, ni un reembolso entero ni uno parcial")
    void reversoYDespuesReembolso() {
        var c = cuota();
        reversar(c.transaccion());

        assertThat(reembolsar(reembolso(c.pago(), "100.00"))).isEqualTo(Resultado.RECHAZADO);
        assertThat(reembolsar(reembolso(c.pago(), "10.00"))).isEqualTo(Resultado.RECHAZADO);
        assertThat(volvio(c)).isEqualByComparingTo("100.00");
    }

    @Test
    @DisplayName("compensa: varios reembolsos parciales suman hasta el importe de la cuota y ni un centavo más")
    void parciales() {
        var c = cuota();
        assertThat(reembolsar(reembolso(c.pago(), "40.00"))).isEqualTo(Resultado.APLICADO);
        assertThat(reembolsar(reembolso(c.pago(), "40.00"))).isEqualTo(Resultado.APLICADO);
        assertThat(reembolsar(reembolso(c.pago(), "20.01"))).isEqualTo(Resultado.RECHAZADO);
        assertThat(reembolsar(reembolso(c.pago(), "20.00"))).isEqualTo(Resultado.APLICADO);
        assertThat(volvio(c)).isEqualByComparingTo("100.00");
    }

    @Test
    @DisplayName(
            "Dado un reembolso hecho por error · Cuando se lo reversa · Entonces la cuota se puede devolver otra vez, una sola")
    void deshacerElReembolso() {
        var c = cuota();
        var primero = reembolso(c.pago(), "100.00");
        reembolsar(primero);
        UUID deshecho = reversar(transaccionDe(primero)).transaccionReversoId();
        assertThat(volvio(c)).isEqualByComparingTo("0.00");

        assertThat(reembolsar(reembolso(c.pago(), "100.00"))).isEqualTo(Resultado.APLICADO);
        rechazaPorDevuelta(() -> pedir(c.transaccion()));
        // Deshacer lo deshecho volveria a poner en pie el primer reembolso, ademas del segundo.
        assertThat(catchThrowableOfType(ErrorDeNegocio.class, () -> pedir(deshecho)))
                .hasMessageContaining("no se deshace");
        assertThat(volvio(c)).isEqualByComparingTo("100.00");
    }

    @Test
    @DisplayName("concurrencia: el reembolso y el reverso de la misma cuota a la vez, entra uno solo")
    void aLaVez() {
        for (int i = 0; i < 10; i++) {
            var c = cuota();
            var r = reembolso(c.pago(), "100.00");
            UUID pedida = pedir(c.transaccion());
            var reverso = CompletableFuture.runAsync(() -> catchThrowable(() -> autorizar(pedida)));
            var devolucion = CompletableFuture.runAsync(() -> reembolsar(r));
            reverso.join();
            devolucion.join();

            assertThat(volvio(c)).isEqualByComparingTo("100.00");
            assertThat(saldoDelLibro(c.quien().billeteraDelGrupo())).isEqualByComparingTo("100.00");
        }
    }

    @Test
    @DisplayName(
            "rechaza: R-BIL-51, la base frena la segunda devolución de cualquier movimiento, sea la vía que sea y en la moneda del original")
    void laBase() {
        // Una acreditacion cualquiera, no una cuota: la regla no mira el tipo.
        UUID movimiento = (UUID) dslFixtura.fetchValue(
                """
                SELECT t.id FROM nucleo_financiero.transaccion_billetera t
                  JOIN nucleo_financiero.movimiento_billetera m ON m.transaccion_id = t.id
                 WHERE m.cuenta_billetera_id = ? AND t.monto_total = 1000 AND t.tipo <> 'APORTE_A_GRUPO' LIMIT 1
                """,
                cuota().quien().billetera());
        assertThat(movimiento).isNotNull();

        assertThat(anotarYDeshacer(movimiento, "600.00", "BOB", "400.00")).isEqualTo("entraron");
        assertThat(anotarYDeshacer(movimiento, "600.00", "BOB", "400.01")).contains("R-BIL-51: se devolveria mas");
        assertThat(anotarYDeshacer(movimiento, "600.00", "USD", "1.00"))
                .contains("R-BIL-51: la devolucion no va en la moneda");
    }

    @Test
    @DisplayName("cuadre: el control que mira la alarma da cero, y cuenta lo que entró sin pasar por la regla")
    void elControl() {
        var c = cuota();
        reembolsar(reembolso(c.pago(), "100.00"));
        String control = "SELECT aportes.fn_ops_devoluciones_de_mas()";
        int antes = (Integer) dslFixtura.fetchValue(control);
        assertThat(antes).isZero();
        UUID otra = cuota().transaccion();

        // Como quedaria un caso de antes de la regla: con el disparador apagado, y sin confirmar.
        assertThat(catchThrowable(() -> dslFixtura.transaction(x -> {
                    var t = org.jooq.impl.DSL.using(x);
                    t.execute("ALTER TABLE nucleo_financiero.devolucion_de_movimiento DISABLE TRIGGER USER");
                    t.execute(
                            """
                            INSERT INTO nucleo_financiero.devolucion_de_movimiento (transaccion_original_id, via, monto, moneda, transaccion_id)
                            VALUES (?, 'REVERSO', 100, 'BOB', ?)
                            """,
                            c.transaccion(),
                            otra);
                    throw new IllegalStateException("da " + t.fetchValue(control));
                })))
                .hasMessage("da 1");
    }

    /** Dos devoluciones del mismo movimiento, una por cada via, sin confirmar. Las dos transacciones son propias: nadie las devolvio. */
    private String anotarYDeshacer(UUID movimiento, String una, String moneda, String otra) {
        var de = java.util.List.of(cuota().transaccion(), cuota().transaccion());
        return catchThrowable(() -> dslFixtura.transaction(x -> {
                    var t = org.jooq.impl.DSL.using(x);
                    String alta =
                            "INSERT INTO nucleo_financiero.devolucion_de_movimiento (transaccion_original_id, via, monto, moneda, transaccion_id) VALUES (?, ?, ?::numeric, ?, ?)";
                    t.execute(alta, movimiento, "REEMBOLSO", una, moneda, de.get(0));
                    t.execute(alta, movimiento, "REVERSO", otra, moneda, de.get(1));
                    throw new IllegalStateException("entraron");
                }))
                .getMessage();
    }
}
