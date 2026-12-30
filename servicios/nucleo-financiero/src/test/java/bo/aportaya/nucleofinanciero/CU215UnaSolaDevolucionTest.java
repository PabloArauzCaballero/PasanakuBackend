package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import bo.aportaya.nucleofinanciero.aplicacion.AporteCobrado;
import bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion.EntradaReverso;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeReembolsos;
import bo.aportaya.nucleofinanciero.aplicacion.ReembolsoEjecutado;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.math.BigDecimal;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * R-BIL-51 · la cuota de quien se fue vuelve una sola vez: por un reembolso, por un reverso o al terminar el grupo. {@code c}
 * pone Bs 200 y su grupo termina; en ningun orden puede recibir mas que eso.
 */
class CU215UnaSolaDevolucionTest extends BaseDeReparto {

    private record Caso(Ciclo ciclo, AporteCobrado extra, BigDecimal antes) {}

    /** El ciclo de siempre, con una segunda cuota de quien se fue. */
    private Caso caso() {
        var c = cicloConRetiro();
        var extra = cobrado(c.c(), "100.00");
        procesar(extra);
        return new Caso(c, extra, saldoDelLibro(c.c().billetera()));
    }

    private BigDecimal recibio(Caso k) {
        return saldoDelLibro(k.ciclo().c().billetera()).subtract(k.antes());
    }

    private static ConsumoDeReembolsos.Resultado reembolsar(ReembolsoEjecutado r) {
        return conRolReal(() -> reembolsos.procesar(r)).resultado();
    }

    private int rechazosAvisados(ReembolsoEjecutado r) {
        return contar(
                "SELECT count(*) FROM nucleo_financiero.evento_dominio WHERE tipo = 'nucleo_financiero.reembolso_rechazado' AND agregado_id = ?",
                r.reembolsoId());
    }

    private static UUID transaccionDe(AporteCobrado a) {
        return (UUID) dslFixtura.fetchValue(
                "SELECT id FROM nucleo_financiero.transaccion_billetera WHERE clave_idempotencia = 'aporte-cobrado:' || ?::text",
                a.pagoId());
    }

    @Test
    @DisplayName(
            "Dado un reparto que espera plata · Cuando después se ejecuta un reembolso de una de esas cuotas · Entonces el reembolso se rechaza, y quien se fue recibe lo que aportó y nada más")
    void reembolsoConElPagoPendiente() {
        var k = caso();
        UUID grupo = k.ciclo().a().grupo();
        entregar(entrega(UUID.randomUUID(), grupo, "200.00", "0.00"));
        repartir(aviso(k.ciclo(), "200.00"));
        assertThat(estadoDe(k.ciclo().solicitud())).isEqualTo("PENDIENTE:SIN_PLATA_EN_EL_GRUPO");
        procesar(cobrado(k.ciclo().a(), "100.00"));
        var r = reembolso(k.extra(), "100.00");

        assertThat(reembolsar(r)).isEqualTo(ConsumoDeReembolsos.Resultado.RECHAZADO);
        assertThat(rechazosAvisados(r)).isEqualTo(1);
        assertThat(dslFixtura
                        .fetchValue(
                                "SELECT payload->>'motivo' FROM nucleo_financiero.evento_dominio WHERE tipo = 'nucleo_financiero.reembolso_rechazado' AND agregado_id = ?",
                                r.reembolsoId())
                        .toString())
                .isEqualTo("APORTE_YA_DEVUELTO");
        cumple("aportes-reembolso-rechazado", "nucleo_financiero.reembolso_rechazado", r.reembolsoId());
        cumple("aportes-aporte-cerrado", "nucleo_financiero.aporte_cerrado", transaccionDe(k.extra()));
        assertThat(recibio(k)).isEqualByComparingTo("0.00");

        procesar(cobrado(k.ciclo().a(), "100.00"));
        reintentar(grupo);
        assertThat(estadoDe(k.ciclo().solicitud())).isEqualTo("PAGADO");
        assertThat(recibio(k)).isEqualByComparingTo("200.00");
        cumple("notificaciones-reparto-pagado", "nucleo_financiero.reparto_pagado", (UUID) dslFixtura.fetchValue(
                "SELECT id FROM nucleo_financiero.reparto_del_cierre WHERE referencia_id = ?",
                k.ciclo().solicitud()));
    }

    @Test
    @DisplayName(
            "Dada una cuota que ya se devolvió al terminar el grupo · Cuando se ejecuta su reembolso o se pide su reverso · Entonces se rechaza y nadie recibe la plata de los demás")
    void yaDevuelta() {
        var k = caso();
        repartir(aviso(k.ciclo(), "200.00"));
        assertThat(recibio(k)).isEqualByComparingTo("200.00");
        procesar(cobrado(k.ciclo().a(), "100.00"));

        assertThat(reembolsar(reembolso(k.extra(), "100.00"))).isEqualTo(ConsumoDeReembolsos.Resultado.RECHAZADO);
        for (UUID transaccion :
                new UUID[] {transaccionDe(k.extra()), pagoDe(k.ciclo().solicitud())}) {
            var rechazo = catchThrowableOfType(
                    ErrorDeNegocio.class,
                    () -> conRolReal(() -> reversoCU.solicitar(
                            new EntradaReverso(
                                    UUID.randomUUID().toString(),
                                    transaccion,
                                    "ERROR_OPERATIVO",
                                    "se cobro por error a quien no correspondia"),
                            reversoCU.porComprobar(transaccion, operadorDe(fixtura.usuario())),
                            operadorDe(fixtura.usuario()))));
            assertThat(rechazo.codigo().toString()).isEqualTo("AP-CU14-01");
            assertThat(rechazo).hasMessageContaining("ya se repartio al terminar el grupo");
        }

        assertThat(recibio(k)).isEqualByComparingTo("200.00");
        assertThat(saldoDelLibro(k.ciclo().a().billeteraDelGrupo())).isEqualByComparingTo("100.00");
    }

    @Test
    @DisplayName(
            "Dada una cuota reembolsada en parte · Cuando termina el grupo · Entonces se devuelve lo que quedaba y la cuota no admite otro reembolso")
    void reembolsadaEnParte() {
        var k = caso();
        assertThat(reembolsar(reembolso(k.extra(), "40.00"))).isEqualTo(ConsumoDeReembolsos.Resultado.APLICADO);

        repartir(aviso(k.ciclo(), "200.00"));
        assertThat(recibio(k)).isEqualByComparingTo("200.00");
        assertThat(saldoDelLibro(k.ciclo().a().billeteraDelGrupo())).isEqualByComparingTo("0.00");

        procesar(cobrado(k.ciclo().a(), "100.00"));
        assertThat(reembolsar(reembolso(k.extra(), "10.00"))).isEqualTo(ConsumoDeReembolsos.Resultado.RECHAZADO);
    }

    @Test
    @DisplayName(
            "compensa: con todo reembolsado antes del cierre no queda un pago pendiente, y las cuotas igual se cierran")
    void todoReembolsado() {
        var k = caso();
        reembolsar(reembolso(k.extra(), "100.00"));

        repartir(aviso(k.ciclo(), "0.00"));

        assertThat(contar(
                        "SELECT count(*) FROM nucleo_financiero.reparto_del_cierre WHERE referencia_id = ?",
                        k.ciclo().solicitud()))
                .isZero();
        assertThat(contar(
                        "SELECT count(*) FROM nucleo_financiero.devolucion_de_movimiento WHERE solicitud_retiro_id = ?",
                        k.ciclo().solicitud()))
                .isEqualTo(2);
    }

    @Test
    @DisplayName(
            "compensa: un reembolso anterior a la regla queda atado a su aporte al aplicar el esquema, una sola vez")
    void reembolsosDeAntes() throws java.io.IOException {
        var k = caso();
        UUID aporte = transaccionDe(k.extra());
        String regla = java.nio.file.Files.readString(raiz().resolve("sql/40_reglas/restricciones.sql"));
        int desde = regla.lastIndexOf("DO $$", regla.indexOf("INSERT INTO nucleo_financiero.devolucion_de_movimiento"));
        String relleno = regla.substring(desde, regla.indexOf("END $$;", desde) + 7);

        // Se arma sin su fila, como lo dejaba el codigo de antes, y no se confirma.
        assertThat(catchThrowable(() -> dslFixtura.transaction(c -> {
                    var t = org.jooq.impl.DSL.using(c);
                    UUID viejo = (UUID) t.fetchOne(
                                    """
                                    INSERT INTO nucleo_financiero.transaccion_billetera
                                    SELECT (jsonb_populate_record(t, jsonb_build_object('id', gen_random_uuid(), 'tipo', 'DEVOLUCION',
                                           'secuencia', (SELECT max(secuencia) + 100000 FROM nucleo_financiero.transaccion_billetera),
                                           'origen_id', gen_random_uuid(), 'asiento_contable_id', NULL, 'monto_total', 40,
                                           'clave_idempotencia', 'reembolso-ejecutado:' || gen_random_uuid()))).*
                                      FROM nucleo_financiero.transaccion_billetera t WHERE id = ? RETURNING id
                                    """,
                                    aporte)
                            .get(0);
                    t.execute(
                            """
                            INSERT INTO nucleo_financiero.movimiento_billetera
                            SELECT (jsonb_populate_record(m, jsonb_build_object('id', gen_random_uuid(), 'transaccion_id', ?::uuid,
                                   'glosa', 'Reembolso ' || gen_random_uuid() || ' del pago ' || ?::text))).*
                              FROM nucleo_financiero.movimiento_billetera m WHERE m.transaccion_id = ? AND m.sentido = 'CREDITO'
                            """,
                            viejo,
                            k.extra().pagoId().toString(),
                            aporte);
                    t.execute(relleno);
                    t.execute(relleno);
                    throw new IllegalStateException(t.fetchOne(
                                    "SELECT count(*) || '/' || min(monto) || '/' || nucleo_financiero.fn_bil_vigente(?) FROM nucleo_financiero.devolucion_de_movimiento WHERE transaccion_original_id = ? AND transaccion_id = ?",
                                    aporte,
                                    aporte,
                                    viejo)
                            .get(0, String.class));
                })))
                .hasStackTraceContaining("1/40.00/60.00");
    }

    @Test
    @DisplayName("concurrencia: el reembolso y el cierre a la vez devuelven la cuota una sola vez")
    void aLaVez() {
        for (int i = 0; i < 10; i++) {
            var k = caso();
            var r = reembolso(k.extra(), "100.00");
            var cierre = CompletableFuture.runAsync(() -> repartir(aviso(k.ciclo(), "200.00")));
            var devolucion = CompletableFuture.supplyAsync(() -> reembolsar(r));

            cierre.join();
            devolucion.join();

            assertThat(recibio(k)).isEqualByComparingTo("200.00");
            assertThat(saldoDelLibro(k.ciclo().a().billeteraDelGrupo())).isEqualByComparingTo("0.00");
        }
    }

    @Test
    @DisplayName(
            "rechaza: R-BIL-51, la base no admite otra devolución ni un reverso de una cuota ya devuelta al cierre")
    void laBase() {
        var k = caso();
        repartir(aviso(k.ciclo(), "200.00"));
        UUID aporte = transaccionDe(k.extra());

        assertThat(catchThrowable(() -> dslFixtura.execute(
                        """
                        INSERT INTO nucleo_financiero.devolucion_de_movimiento (transaccion_original_id, via, monto, moneda, solicitud_retiro_id)
                        VALUES (?, 'CIERRE', 0, 'BOB', gen_random_uuid())
                        """,
                        aporte)))
                .hasStackTraceContaining("R-BIL-51");
        assertThat(catchThrowable(() -> dslFixtura.execute(
                        """
                        INSERT INTO nucleo_financiero.devolucion_de_movimiento (transaccion_original_id, via, monto, moneda, transaccion_id)
                        SELECT id, 'REVERSO', 1, 'BOB', id FROM nucleo_financiero.transaccion_billetera WHERE id = ?
                        """,
                        aporte)))
                .hasStackTraceContaining("R-BIL-51");
        assertThat(catchThrowable(() -> dslFixtura.execute(
                        """
                        INSERT INTO nucleo_financiero.transaccion_billetera
                        SELECT (jsonb_populate_record(t, jsonb_build_object('id', gen_random_uuid(), 'tipo', 'DEVOLUCION',
                               'secuencia', (SELECT max(secuencia) + 100000 FROM nucleo_financiero.transaccion_billetera), 'origen_id', gen_random_uuid(), 'asiento_contable_id', NULL,
                               'clave_idempotencia', 'reembolso-ejecutado:' || gen_random_uuid()))).*
                          FROM nucleo_financiero.transaccion_billetera t WHERE id = ?
                        """,
                        aporte)))
                .hasStackTraceContaining("R-BIL-51");
    }

    @Test
    @DisplayName("rechaza: R-BIL-52, la base no admite un segundo cierre del mismo grupo")
    void unSoloCierre() {
        var k = caso();
        repartir(aviso(k.ciclo(), "200.00"));
        assertThat(catchThrowable(() -> dslFixtura.execute(
                        """
                        INSERT INTO nucleo_financiero.cierre_de_grupo
                        SELECT (jsonb_populate_record(c, jsonb_build_object('id', gen_random_uuid()))).*
                          FROM nucleo_financiero.cierre_de_grupo c WHERE grupo_id = ?
                        """,
                        k.ciclo().a().grupo())))
                .hasStackTraceContaining("uq_cierre_de_grupo_grupo");
    }

    private static UUID pagoDe(UUID solicitud) {
        return (UUID) dslFixtura.fetchValue(
                "SELECT transaccion_id FROM nucleo_financiero.reparto_del_cierre WHERE referencia_id = ?", solicitud);
    }

    private static java.nio.file.Path raiz() {
        var p = java.nio.file.Path.of("").toAbsolutePath();
        while (!java.nio.file.Files.isRegularFile(p.resolve("settings.gradle.kts"))) {
            p = p.getParent();
        }
        return p;
    }

    /** Lo que sale por el outbox tiene los campos del pacto, y ninguno mas. */
    private static void cumple(String pacto, String tipo, UUID agregado) {
        try {
            var p = raiz();
            String archivo = "contratos/pactos/nucleo-financiero-" + pacto + ".json";
            var campos = new java.util.TreeSet<String>();
            JSON.readTree(p.resolve(archivo).toFile())
                    .path("campos")
                    .fieldNames()
                    .forEachRemaining(campos::add);
            var salio = new java.util.TreeSet<String>();
            JSON.readTree(String.valueOf(dslFixtura.fetchValue(
                            "SELECT payload::text FROM nucleo_financiero.evento_dominio WHERE tipo = ? AND agregado_id = ?",
                            tipo,
                            agregado)))
                    .fieldNames()
                    .forEachRemaining(salio::add);
            assertThat(salio).isEqualTo(campos);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }
}
