package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import bo.aportaya.nucleofinanciero.aplicacion.CU12TransferirSaldo.EntradaTransferencia;
import bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion.EntradaReverso;
import bo.aportaya.nucleofinanciero.dominio.SituacionContable;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * El asiento que les falta a las operaciones de antes de R-CTB-19: corre el archivo de docs/operacion tal cual. Una vieja se
 * arma con una real a la que se le quita el asiento. Datos sinteticos.
 */
class CU24ControlPrevioDelLibroTest extends BaseDePagoAlAliado {

    private static final String AGREGAR = "docs/operacion/control-previo-del-libro-agregar.sql";

    private UUID remitente;
    private UUID origen;
    private UUID destino;

    @BeforeEach
    void dosPersonas() {
        fixtura.tipoDeCambioDeHoy();
        fixtura.limite("TRANSFERENCIA", "ESTANDAR", "MES", new BigDecimal("100000.00"), null);
        remitente = fixtura.usuario();
        origen = fixtura.billetera(remitente, "ESTANDAR", new BigDecimal("1000.00"));
        destino = fixtura.billetera(fixtura.usuario(), "ESTANDAR", new BigDecimal("0.00"));
    }

    @AfterEach
    void limpiar() {
        fixtura.limpiarBilleteras();
    }

    private UUID transferir(String monto) {
        return transaccion
                .execute(t -> transferenciaCU.ejecutar(
                        new EntradaTransferencia(
                                "vieja-" + UUID.randomUUID(),
                                origen,
                                destino,
                                Dinero.de(monto, Moneda.BOB),
                                "prueba",
                                Optional.empty(),
                                Optional.empty()),
                        contextoDe(remitente)))
                .transaccionId();
    }

    private UUID reversar(UUID t) {
        return Reversos.pedirYAutorizar(
                        transaccion,
                        reversoCU,
                        new EntradaReverso("r-" + t, t, "ERROR_OPERATIVO", "Se transfirio a la persona equivocada"),
                        operadorDe(fixtura.usuario()),
                        fixtura.usuario())
                .transaccionReversoId();
    }

    /** Deja la transferencia (y su reverso) como las escribia la version anterior: movio la plata y el mayor no se entero. */
    private void quitarleElAsiento(UUID t) {
        AntesDeLaRegla.hacer(dslFixtura, () -> {
            dslFixtura.transaction(x -> {
                var d = x.dsl();
                d.execute("SET LOCAL session_replication_role = replica");
                d.execute(
                        "UPDATE nucleo_financiero.transaccion_billetera SET asiento_contable_id = NULL WHERE id = ? OR (tipo = 'REVERSO' AND origen_id = ?)",
                        t,
                        t);
                d.execute(
                        "DELETE FROM nucleo_financiero.movimiento_contable m USING nucleo_financiero.asiento_contable a WHERE a.id = m.asiento_id AND a.origen_id = ?",
                        t);
                d.execute("DELETE FROM nucleo_financiero.asiento_contable WHERE origen_id = ?", t);
            });
            return null;
        });
    }

    /** El archivo, sin las ordenes que son de psql. */
    private static void agregar() {
        String sql = leer(AGREGAR).lines().filter(l -> !l.startsWith("\\")).collect(Collectors.joining("\n"));
        dslFixtura.connection(c -> {
            c.setAutoCommit(true);
            try (var s = c.createStatement()) {
                s.execute("SET aportaya.saldo_usuarios_bob = '"
                        + FixturaDeEspejo.actual().codigoSaldoUsuarios() + "'");
                s.execute("SET aportaya.saldo_grupos_bob = '" + codigoDeGrupos() + "'");
                s.execute(sql);
            }
        });
    }

    private static String leer(String ruta) {
        Path p = Path.of("").toAbsolutePath();
        while (!Files.isRegularFile(p.resolve(ruta))) {
            p = p.getParent();
        }
        try {
            return Files.readString(p.resolve(ruta));
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private static List<String> asientos(UUID t) {
        return dslFixtura
                .fetch(
                        """
                        SELECT a.estado, a.fecha > now() - interval '5 minutes' AS de_hoy, a.glosa LIKE '%' || ? || '%' AS lo_nombra,
                               sum(m.debe) AS debe, sum(m.haber) AS haber
                          FROM nucleo_financiero.asiento_contable a
                          JOIN nucleo_financiero.movimiento_contable m ON m.asiento_id = a.id
                         WHERE a.origen_id = ? GROUP BY a.id ORDER BY a.numero
                        """,
                        t.toString(), t)
                .map(f -> f.get(0) + " " + f.get(1) + " " + f.get(2) + " " + f.get(3) + " " + f.get(4));
    }

    @Test
    @DisplayName(
            "cuadre: a una transferencia vieja se le agrega su asiento con fecha de hoy, y correrlo de nuevo no agrega nada")
    void unaVieja() {
        UUID t = transferir("120.50");
        quitarleElAsiento(t);
        Asentado.exigirQueFalte(dslFixtura, t, SituacionContable.SIN_ASIENTO);

        agregar();
        agregar();

        assertThat(asientos(t)).containsExactly("CONFIRMADO true true 120.50 120.50");
        Asentado.exigir(dslFixtura, t);
    }

    @Test
    @DisplayName("compensa: a una vieja ya reversada se le agregan el asiento y su contra-asiento, una sola vez")
    void yaReversada() {
        UUID t = transferir("80.00");
        reversar(t);
        quitarleElAsiento(t);

        agregar();
        agregar();

        assertThat(asientos(t)).containsExactly("CONFIRMADO true true 80.00 80.00", "REVERSADO true true 80.00 80.00");
        Asentado.exigir(dslFixtura, t);
    }

    @Test
    @DisplayName("compensa: reversar una vieja despues de agregarle el asiento escribe el contra-asiento")
    void reversarDespues() {
        UUID t = transferir("0.01");
        quitarleElAsiento(t);
        agregar();

        reversar(t);
        agregar();

        assertThat(asientos(t)).hasSize(2).last().asString().startsWith("REVERSADO true");
        Asentado.exigir(dslFixtura, t);
    }

    /** SINTETICO: otra cuenta de pasivo, para distinguir lo que se le debe al grupo. */
    private static String codigoDeGrupos() {
        return FixturaDeEspejo.actual().codigoSaldoUsuarios().replace("RC-2-", "RC-5-");
    }

    @Test
    @DisplayName(
            "cuadre: a una vieja hacia un grupo, el haber va al pasivo con los grupos y el asiento es de ese grupo")
    void haciaUnGrupo() {
        UUID grupo = dslFixtura
                .fetchOne(
                        "SELECT grupo_id FROM aportes.obligacion_aporte WHERE id = ?",
                        obligaciones.obligacionDeAporte(fixtura.usuario()))
                .get(0, UUID.class);
        UUID t = transferir("33.33");
        quitarleElAsiento(t);
        // Hoy se rechaza (AP-CU12-24): se le cambia el destino a una que ya existia.
        dslFixtura.transaction(x -> {
            x.dsl().execute("SET LOCAL session_replication_role = replica");
            x.dsl()
                    .execute(
                            "UPDATE nucleo_financiero.cuenta_billetera SET tipo = 'GRUPO', usuario_id = NULL, grupo_id = ? WHERE id = ?",
                            grupo,
                            destino);
        });

        agregar();

        assertThat(dslFixtura
                        .fetch(
                                """
                                SELECT c.codigo, m.debe, m.haber FROM nucleo_financiero.asiento_contable a
                                  JOIN nucleo_financiero.movimiento_contable m ON m.asiento_id = a.id
                                  JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id
                                 WHERE a.origen_id = ? AND a.grupo_id = ? ORDER BY m.debe DESC
                                """,
                                t,
                                grupo)
                        .map(f -> f.get(0) + " " + f.get(1) + " " + f.get(2)))
                .containsExactly(
                        FixturaDeEspejo.actual().codigoSaldoUsuarios() + " 33.33 0.00",
                        codigoDeGrupos() + " 0.00 33.33");
        Asentado.exigir(dslFixtura, t);
    }

    @Test
    @DisplayName("cuadre: a una compra a un aliado sin negocio detras tambien se le agrega, con su reverso")
    void compraSinNegocio() {
        UUID t = pagar("compra-vieja-" + retencion, retencion, publicidad).transaccionId();
        reversar(t);
        quitarleElAsiento(t);

        agregar();
        agregar();

        assertThat(asientos(t))
                .containsExactly("CONFIRMADO true true 120.00 120.00", "REVERSADO true true 120.00 120.00");
        Asentado.exigir(dslFixtura, t);
    }

    @Test
    @DisplayName("cuadre: a una inversion vieja se le agrega recien cuando su custodia declara la cuenta")
    void inversionVieja() {
        UUID custodia = sistemaFx.custodiaDeInversion("BOB");
        UUID plan = dslFixtura
                .fetchOne("SELECT cuenta_contable_id FROM nucleo_financiero.cuenta_billetera WHERE id = ?", custodia)
                .get(0, UUID.class);
        UUID apartado = retenerInversion(remitente, origen, "70.00", UUID.randomUUID());
        UUID t = transaccion
                .execute(x -> ejecucionCU.debitarInversion(
                        new bo.aportaya.nucleofinanciero.aplicacion.CU13EjecutarConDestino.EntradaDebito(
                                "inv-" + apartado, apartado, Dinero.de("70.00", Moneda.BOB), Optional.of(remitente)),
                        comoServicio("SERVICIO_INVERSIONES")))
                .transaccionId();
        quitarleElAsiento(t);
        String declarar = "UPDATE nucleo_financiero.cuenta_billetera SET cuenta_contable_id = ? WHERE id = ?";
        dslFixtura.execute(
                "UPDATE nucleo_financiero.cuenta_billetera SET cuenta_contable_id = NULL WHERE id = ?", custodia);
        try {
            agregar();
            assertThat(asientos(t)).isEmpty();
        } finally {
            dslFixtura.execute(declarar, plan, custodia);
        }

        agregar();

        assertThat(asientos(t)).containsExactly("CONFIRMADO true true 70.00 70.00");
        Asentado.exigir(dslFixtura, t);
    }

    @Test
    @DisplayName("rechaza: si la politica de fila esconde billeteras corta con error, y no agrega nada")
    void sinVerTodo() {
        UUID t = transferir("10.00");
        quitarleElAsiento(t);
        String sql = leer("docs/operacion/control-previo-del-libro.sql")
                .lines()
                .filter(l -> !l.startsWith("\\"))
                .collect(Collectors.joining("\n"));

        Throwable rechazo = catchThrowable(() -> dslFixtura.connection(c -> {
            c.setAutoCommit(true);
            try (var s = c.createStatement()) {
                s.execute("SET ROLE svc_nucleo_financiero");
                try {
                    s.execute(sql);
                } finally {
                    s.execute("ROLLBACK");
                    s.execute("RESET ROLE");
                }
            }
        }));

        assertThat(rechazo).hasStackTraceContaining("row-level security");
        assertThat(asientos(t)).isEmpty();
        agregar();
    }
}
