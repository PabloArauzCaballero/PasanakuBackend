package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import bo.aportaya.nucleofinanciero.aplicacion.CU12TransferirSaldo.EntradaTransferencia;
import bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion.EntradaReverso;
import bo.aportaya.nucleofinanciero.aplicacion.IndicadoresFinancieros;
import bo.aportaya.nucleofinanciero.infraestructura.IndicadoresDelMayorRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-12 y CU-24 · toda transferencia deja su asiento, en la misma transaccion y una sola vez. Datos sinteticos. */
class CU12AsientoDeTransferenciaTest extends BaseDeBilletera {

    private static final String CONCEPTO = "para el almuerzo de Juana";

    private UUID remitente;
    private UUID origen;
    private UUID destino;
    private ContextoSesion ctx;

    @BeforeEach
    void dosPersonas() {
        fixtura.tipoDeCambioDeHoy();
        fixtura.limite("TRANSFERENCIA", "ESTANDAR", "MES", new BigDecimal("100000.00"), null);
        remitente = fixtura.usuario();
        origen = fixtura.billetera(remitente, "ESTANDAR", new BigDecimal("1000.00"));
        destino = fixtura.billetera(fixtura.usuario(), "ESTANDAR", new BigDecimal("0.00"));
        ctx = contextoDe(remitente);
    }

    @AfterEach
    void limpiar() {
        fixtura.limpiarBilleteras();
    }

    private static Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    private UUID transferir(UUID hacia, Dinero monto, String clave) {
        return transaccion
                .execute(t -> transferenciaCU.ejecutar(
                        new EntradaTransferencia(
                                clave, origen, hacia, monto, CONCEPTO, Optional.empty(), Optional.empty()),
                        ctx))
                .transaccionId();
    }

    /** Cuenta, debe y haber de los asientos de esa transaccion y de los que los reversan. */
    private static List<String> lineas(UUID transaccionId) {
        return dsl.fetch(
                        """
                        SELECT c.codigo, m.debe, m.haber FROM nucleo_financiero.asiento_contable a
                          JOIN nucleo_financiero.movimiento_contable m ON m.asiento_id = a.id
                          JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id
                         WHERE a.origen_id = ? ORDER BY a.numero, m.debe DESC
                        """,
                        transaccionId)
                .map(f -> f.get(0) + " " + f.get(1) + " " + f.get(2));
    }

    /** De que billetera es cada linea, debe primero. */
    private static List<String> billeterasDe(UUID transaccionId) {
        return dsl.fetch(
                        """
                        SELECT m.auxiliar_id FROM nucleo_financiero.asiento_contable a
                          JOIN nucleo_financiero.movimiento_contable m ON m.asiento_id = a.id
                         WHERE a.origen_id = ? ORDER BY a.numero, m.debe DESC
                        """,
                        transaccionId)
                .map(f -> String.valueOf(f.get(0)));
    }

    @Test
    @DisplayName(
            "cuadre: entre personas: debe y haber en el pasivo con las personas, enlazado, y repetir la clave no repite el asiento")
    void entrePersonas() {
        String usuarios = FixturaDeEspejo.actual().codigoSaldoUsuarios();
        UUID t = transferir(destino, bob("120.50"), "p2p-" + remitente);
        assertThat(transferir(destino, bob("120.50"), "p2p-" + remitente)).isEqualTo(t);

        Asentado.exigir(dslFixtura, t);
        assertThat(lineas(t)).containsExactly(usuarios + " 120.50 0.00", usuarios + " 0.00 120.50");
        assertThat(billeterasDe(t)).containsExactly(origen.toString(), destino.toString());
        assertThat(contar(
                        """
                        SELECT count(*) FROM nucleo_financiero.transaccion_billetera t
                          JOIN nucleo_financiero.asiento_contable a ON a.id = t.asiento_contable_id AND a.origen_id = t.id
                         WHERE t.id = ? AND a.origen_tipo = 'BILLETERA'
                        """,
                        t))
                .isEqualTo(1);
        System.out.println("ASIENTO | entre personas | " + lineas(t));
    }

    @Test
    @DisplayName("Dado dos transferencias entre personas y el reverso de una"
            + " · Cuando se calcula lo transferido del día"
            + " · Entonces suma solo la que sigue en pie, leída del mayor")
    void transferidoDelDia() {
        BigDecimal antes = transferidoHoy();

        transferir(destino, bob("120.50"), "tab-a-" + remitente);
        UUID devuelta = transferir(destino, bob("80.00"), "tab-b-" + remitente);
        Reversos.pedirYAutorizar(
                transaccion,
                reversoCU,
                new EntradaReverso(
                        "r-" + devuelta, devuelta, "ERROR_OPERATIVO", "Se transfirio a la persona equivocada"),
                operadorDe(fixtura.usuario()),
                fixtura.usuario());

        assertThat(transferidoHoy().subtract(antes)).isEqualByComparingTo("120.50");
    }

    /** El indicador tal como se publica, calculado como lo hace el servicio: en contexto de sistema. */
    private BigDecimal transferidoHoy() {
        var sistema = ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
        var hoy = PeriodoDeTablero.dia(LocalDate.now(Reloj.ZONA));
        return transaccion
                .execute(t -> new Datos(dsl)
                        .conContexto(sistema, d -> new IndicadoresFinancieros(new IndicadoresDelMayorRepositorio())
                                .calcular(d, hoy)))
                .stream()
                .map(c -> c.indicador())
                .filter(i -> i.codigo().equals("TRANSFERIDO_ENTRE_PERSONAS") && i.moneda() == Moneda.BOB)
                .map(i -> i.valor() == null ? BigDecimal.ZERO : i.valor())
                .findFirst()
                .orElseThrow();
    }

    @Test
    @DisplayName("compensa: el reverso escribe el contra-asiento")
    void reverso() {
        UUID t = transferir(destino, bob("80.00"), "rev-" + remitente);
        UUID original = dsl.fetchOne(
                        "SELECT asiento_contable_id FROM nucleo_financiero.transaccion_billetera WHERE id = ?", t)
                .get(0, UUID.class);

        Reversos.pedirYAutorizar(
                transaccion,
                reversoCU,
                new EntradaReverso("r-" + t, t, "ERROR_OPERATIVO", "Se transfirio a la persona equivocada"),
                operadorDe(fixtura.usuario()),
                fixtura.usuario());

        assertThat(contar(
                        "SELECT count(*) FROM nucleo_financiero.asiento_contable WHERE asiento_reversa_id = ? AND estado = 'REVERSADO'",
                        original))
                .isEqualTo(1);
        // Cada linea del contra-asiento queda en la misma billetera que la que anula: debe primero, al reves.
        assertThat(billeterasDe(t))
                .containsExactly(origen.toString(), destino.toString(), destino.toString(), origen.toString());
        Asentado.exigir(dslFixtura, t);
    }

    @Test
    @DisplayName("cuadre: el concepto que escribe la persona no llega al mayor")
    void sinDatosPersonales() {
        UUID t = transferir(destino, bob("10.00"), "pii-" + remitente);
        assertThat(contar(
                        """
                        SELECT count(*) FROM nucleo_financiero.asiento_contable a
                          JOIN nucleo_financiero.movimiento_contable m ON m.asiento_id = a.id
                         WHERE a.origen_id = ? AND (a.glosa || m.descripcion) LIKE '%Juana%'
                        """,
                        t))
                .isZero();
    }

    @Test
    @DisplayName("rechaza: en una moneda sin cuenta del plan no se transfiere y no queda nada")
    void sinCuentaDelPlan() {
        Throwable rechazo = catchThrowable(() -> transaccion.execute(t -> FixturaDeEspejo.actual()
                .transferencia()
                .asentar(
                        dsl,
                        UUID.randomUUID(),
                        Dinero.de("5.00", Moneda.USD),
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        ctx)));

        assertThat(rechazo).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> assertThat(
                        e.codigo().valor())
                .isEqualTo("AP-CU24-02"));
    }

    @Test
    @DisplayName("concurrencia: ocho envios a la vez con la misma clave dejan una transferencia y un asiento")
    void mismaClaveALaVez() {
        var envios = IntStream.range(0, 8)
                .mapToObj(i ->
                        CompletableFuture.supplyAsync(() -> transferir(destino, bob("25.00"), "conc-" + remitente)))
                .toList();
        var ids = envios.stream().map(CompletableFuture::join).distinct().toList();
        assertThat(ids).hasSize(1);
        assertThat(lineas(ids.get(0))).hasSize(2);
    }

    @Test
    @DisplayName("rechaza: la base no deja nacer una transferencia sin asiento (R-CTB-19)")
    void laBaseLoExige() {
        Throwable rechazo = catchThrowable(() -> dslFixtura.execute(
                """
                INSERT INTO nucleo_financiero.transaccion_billetera
                    (tipo, estado, moneda, monto_total, origen_tipo, origen_id, canal, clave_idempotencia, hash_registro)
                VALUES ('TRANSFERENCIA_P2P', 'APLICADA', 'BOB', 1, 'TRANSFERENCIA_P2P', gen_random_uuid(), 'APP', ?, repeat('a', 64))
                """,
                "sin-asiento-" + remitente));
        assertThat(rechazo).hasStackTraceContaining("ck_transferencia_con_asiento");
    }
}
