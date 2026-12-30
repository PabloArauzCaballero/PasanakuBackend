package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.IngresoAlFondo.ReembolsoAplicado;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * El fondo ya gasto un recargo que hay que devolver. A la persona nucleo le devuelve todo igual; aca no se descuenta una
 * parte ni se reintenta para siempre: queda un pendiente para Tesoreria (R-GAR-20). Contra PostgreSQL real y rol del servicio.
 */
class CU29DevolucionSinSaldoTest extends BaseDeRecargoYReverso {

    /** Anota el recargo de 25 y deja en el fondo solo lo que se pide, como si una cobertura hubiera gastado el resto. */
    private Caso conSaldo(String queda) {
        var c = caso();
        anotar(c.recargo());
        fijarSaldo(c, queda);
        return c;
    }

    private static void fijarSaldo(Caso c, String saldo) {
        dslFixtura.execute(
                "UPDATE garantia.fondo_garantia SET saldo_disponible = ?::numeric WHERE id = ?", saldo, c.fondo());
    }

    private static BigDecimal saldo(Caso c) {
        return (BigDecimal)
                dslFixtura.fetchValue("SELECT saldo_disponible FROM garantia.fondo_garantia WHERE id = ?", c.fondo());
    }

    private static int cuantos(String consulta, Object... valores) {
        return ((Number) dslFixtura.fetchValue(consulta, valores)).intValue();
    }

    private static int pendientes(Caso c) {
        return cuantos("SELECT count(*) FROM garantia.devolucion_sin_saldo WHERE fondo_id = ?", c.fondo());
    }

    private static int ajustes(Caso c) {
        return cuantos(
                "SELECT count(*) FROM garantia.movimiento_fondo WHERE fondo_id = ? AND tipo = 'AJUSTE_CONTABLE'",
                c.fondo());
    }

    @Test
    @DisplayName(
            "rechaza descontar 25 de un fondo con 10: queda UN pendiente, el evento se cierra y el saldo no cambia")
    void noAlcanza() {
        var c = conSaldo("10.00");

        assertThat(revertir(c.reverso()).name()).isEqualTo("PENDIENTE_DE_TESORERIA");

        assertThat(saldo(c)).isEqualByComparingTo("10.00");
        assertThat(ajustes(c)).isZero();
        assertThat(cuantos(
                        "SELECT count(*) FROM garantia.evento_consumido WHERE id_evento = ?",
                        c.reverso().eventoId()))
                .isEqualTo(1);
        var p = dslFixtura.fetchSingle(
                "SELECT camino, transaccion_devolucion_id, monto, moneda, saldo_del_fondo FROM garantia.devolucion_sin_saldo WHERE fondo_id = ?",
                c.fondo());
        assertThat(p.get(0)).isEqualTo("REVERSO_TRANSACCION");
        assertThat(p.get(1)).isEqualTo(c.reverso().transaccionReversoId());
        assertThat((BigDecimal) p.get(2)).isEqualByComparingTo("25.00");
        assertThat(p.get(3)).isEqualTo("BOB");
        assertThat((BigDecimal) p.get(4)).isEqualByComparingTo("10.00");
    }

    @Test
    @DisplayName("cuadre: con el saldo justo se descuenta entero; con un centavo menos, queda pendiente")
    void elBorde() {
        var justo = conSaldo("25.00");
        assertThat(revertir(justo.reverso()).name()).isEqualTo("REVERTIDO");
        assertThat(saldo(justo)).isEqualByComparingTo("0.00");
        assertThat(pendientes(justo)).isZero();

        var corto = conSaldo("24.99");
        assertThat(revertir(corto.reverso()).name()).isEqualTo("PENDIENTE_DE_TESORERIA");
        assertThat(saldo(corto)).isEqualByComparingTo("24.99");
    }

    @Test
    @DisplayName(
            "evento duplicado: repetido con otro eventoId, y aunque el fondo vuelva a tener saldo, no se descuenta solo")
    void noSeAplicaSolo() {
        var c = conSaldo("10.00");
        revertir(c.reverso());
        fijarSaldo(c, "500.00");
        var otraVez = new bo.aportaya.garantia.aplicacion.IngresoAlFondo.TransaccionReversada(
                UUID.randomUUID(),
                UUID.randomUUID(),
                c.recargo().transaccionId(),
                c.reverso().transaccionReversoId(),
                c.reverso().origenTipo());

        assertThat(revertir(otraVez).name()).isEqualTo("DUPLICADO");

        assertThat(saldo(c)).isEqualByComparingTo("500.00");
        assertThat(pendientes(c)).isEqualTo(1);
    }

    @Test
    @DisplayName("evento duplicado: una devolucion que ya se desconto no crea un pendiente aunque despues falte saldo")
    void yaDescontada() {
        var c = conSaldo("25.00");
        revertir(c.reverso());
        var otraVez = new bo.aportaya.garantia.aplicacion.IngresoAlFondo.TransaccionReversada(
                UUID.randomUUID(),
                UUID.randomUUID(),
                c.recargo().transaccionId(),
                c.reverso().transaccionReversoId(),
                c.reverso().origenTipo());
        assertThat(revertir(otraVez).name()).isEqualTo("DUPLICADO");
        assertThat(pendientes(c)).isZero();
        assertThat(ajustes(c)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "concurrencia: dos reembolsos de 15 a la vez con 20 en el fondo; uno se descuenta y el otro queda pendiente")
    void dosALaVez() throws Exception {
        try (var hilos = Executors.newFixedThreadPool(2)) {
            for (int ronda = 0; ronda < 30; ronda++) {
                var c = conSaldo("20.00");
                Callable<String> uno = () -> reembolsar(c);
                for (var f : hilos.invokeAll(List.of(uno, uno))) {
                    f.get();
                }
                assertThat(saldo(c)).isEqualByComparingTo("5.00");
                assertThat(ajustes(c)).isEqualTo(1);
                assertThat(pendientes(c)).isEqualTo(1);
            }
        }
    }

    private String reembolsar(Caso c) {
        var r = new ReembolsoAplicado(
                UUID.randomUUID(),
                UUID.randomUUID(),
                c.recargo().transaccionId(),
                UUID.randomUUID(),
                c.grupo(),
                Dinero.de("30.00", Moneda.BOB),
                Dinero.de("15.00", Moneda.BOB),
                "FONDO_GARANTIA");
        return COMO_SERVICIO.execute(t -> ingreso.reembolsar(r)).name();
    }

    @Test
    @DisplayName("rechaza: R-GAR-20, el rol del servicio no edita ni borra un pendiente")
    void sellado() {
        var c = conSaldo("10.00");
        revertir(c.reverso());
        for (String sentencia : List.of(
                "UPDATE garantia.devolucion_sin_saldo SET monto = 1 WHERE fondo_id = ?",
                "DELETE FROM garantia.devolucion_sin_saldo WHERE fondo_id = ?")) {
            assertThatThrownBy(() -> comoElServicio().execute(sentencia, c.fondo()))
                    .hasStackTraceContaining("permission denied");
        }
        assertThat(pendientes(c)).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza: AP-CU29-02, con un pendiente abierto el fondo no se reparte; resuelto con su movimiento, si")
    void noSeRepartePendiente() {
        var c = conSaldo("10.00");
        fixtura.aportarAlFondo(c.fondo(), fixtura.otroParticipante(c.grupo()), "10.00", "10.00");
        revertir(c.reverso());
        var pedido = new bo.aportaya.garantia.aplicacion.CU29DevolverFondo.EntradaDevolucion(c.grupo(), true, 0);
        var gestor = contextoDe(fixtura.usuario());

        assertThatThrownBy(() -> transaccion.execute(t -> devolucionCU.devolver(pedido, gestor)))
                .hasMessageContaining("Tesoreria");
        assertThat(saldo(c)).isEqualByComparingTo("10.00");

        // Una persona lo resuelve: el movimiento que faltaba, con la referencia de la devolucion.
        dslFixtura.execute(
                """
                INSERT INTO garantia.movimiento_fondo
                  (fondo_id, tipo, monto, saldo_resultante, referencia_tipo, referencia_id, descripcion, fecha,
                   clave_idempotencia)
                VALUES (?, 'AJUSTE_CONTABLE', 25, 10, 'REVERSO_TRANSACCION', ?, 'Resuelto (sintetico)', now(), 'sintetico')
                """,
                c.fondo(),
                c.reverso().transaccionReversoId());
        assertThat(transaccion
                        .execute(t -> devolucionCU.devolver(pedido, gestor))
                        .totalDevuelto()
                        .monto())
                .isEqualByComparingTo("10.00");
    }

    @Test
    @DisplayName("rechaza: AP-CU31-06, con un pendiente abierto el cierre del ciclo tampoco reparte")
    void noCierraElCiclo() {
        var c = conSaldo("10.00");
        revertir(c.reverso());
        var cierre = new bo.aportaya.garantia.aplicacion.CierreDelCicloDelFondo(
                new bo.aportaya.plataforma.datos.Datos(dsl),
                transaccion,
                new bo.aportaya.garantia.infraestructura.FondoRepositorio(),
                new bo.aportaya.garantia.infraestructura.DeudaRepositorio(),
                (grupo, moneda) -> java.util.Optional.of(Dinero.de("10.00", moneda)),
                (grupo, aportantes) -> java.util.Optional.of(java.util.Map.of()),
                new bo.aportaya.plataforma.mensajeria.Outbox("garantia"),
                bo.aportaya.plataforma.dominio.Reloj.delSistema(),
                new bo.aportaya.garantia.aplicacion.RepartoDeRecargosSobrantes(
                        false, (g, m) -> java.util.Optional.empty()));
        assertThatThrownBy(() -> cierre.cerrar(c.grupo(), Moneda.BOB, true, UUID.randomUUID()))
                .hasMessageContaining("Tesoreria");
        assertThat(saldo(c)).isEqualByComparingTo("10.00");
    }
}
