package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.aportes.aplicacion.MoraDeCuotasVencidas;
import bo.aportaya.aportes.infraestructura.AuditoriaRepositorio;
import bo.aportaya.aportes.infraestructura.MoraAlAbrirRepositorio;
import bo.aportaya.aportes.infraestructura.MoraAlAbrirRepositorio.PasadaAMora;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.jooq.DSLContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * REV-19, segunda pasada (revisora, no ejecutora). Intenta romper el disparador diario de EJEC-19b
 * ({@code MoraDeCuotasVencidas.alVencer}) contra Postgres real con el rol svc_aportes. Datos sinteticos.
 */
class CU21R19SegundaPasadaMoraTest extends BaseDeMoraAlAbrir {

    @Test
    @DisplayName(
            "REV19b · fallo inyectado despues del UPDATE, la bitacora y el outbox del vencimiento diario: no queda nada; la corrida siguiente lo hace una vez")
    void falloEnElVencimientoRevierteTodo() {
        var g = grupoConPeriodoUnoGenerado(2);
        var cuotas = cuotasDelUno(g);
        var rompe =
                new MoraDeCuotasVencidas(
                        new MoraAlAbrirRepositorio(),
                        new AuditoriaRepositorio(),
                        new Outbox("aportes"),
                        new bo.aportaya.plataforma.mensajeria.Consumidos("aportes"),
                        el(GRACIA_1.plusDays(1))) {
                    @Override
                    public List<PasadaAMora> alVencer(DSLContext d, UUID correlationId) {
                        var pasadas = super.alVencer(d, correlationId);
                        assertThat(pasadas).hasSize(2);
                        throw new IllegalStateException("fallo inyectado por REV-19b despues de escribir todo");
                    }
                };
        assertThatThrownBy(() -> transaccion.execute(t -> {
                    dsl.execute("SET LOCAL ROLE svc_aportes");
                    var ctx = ContextoSesion.deSistema(
                            UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
                    return new Datos(dsl).conContexto(ctx, d -> rompe.alVencer(d, UUID.randomUUID()));
                }))
                .hasMessageContaining("fallo inyectado");
        for (UUID c : cuotas) {
            assertThat(estado(c)).isEqualTo("PENDIENTE");
            assertThat(rastros(c)).isZero();
            assertThat(avisosDeMora(c)).isZero();
        }
        assertThat(vencer(el(GRACIA_1.plusDays(1)))).isEqualTo(2);
        for (UUID c : cuotas) {
            assertThat(estado(c)).isEqualTo("EN_MORA");
            assertThat(rastros(c)).isEqualTo(1);
            assertThat(avisosDeMora(c)).isEqualTo(1);
        }
        System.out.println(
                "REV19b FALLO-INYECTADO | tras fallo: PENDIENTE x2, 0 rastros, 0 avisos | reintento: EN_MORA x2, 1 rastro y 1 aviso c/u");
    }

    @Test
    @DisplayName(
            "REV19b · un pago tiene la fila cuando corre el vencimiento diario: el vencimiento espera, ve PAGADO y no la pasa a mora")
    void pagoYVencimientoALaVez() throws Exception {
        var g = grupoConPeriodoUnoGenerado(1);
        UUID cuota = cuotasDelUno(g).get(0);
        var tomada = new CountDownLatch(1);
        var soltar = new CountDownLatch(1);
        var hilos = Executors.newFixedThreadPool(2);
        int enMora;
        try {
            var pago = hilos.submit(() -> transaccion.execute(t -> {
                dsl.execute(
                        "UPDATE aportes.obligacion_aporte SET monto_pagado = monto_esperado, estado = 'PAGADO' WHERE id = ?",
                        cuota);
                tomada.countDown();
                try {
                    assertThat(soltar.await(30, TimeUnit.SECONDS)).isTrue();
                } catch (InterruptedException ex) {
                    throw new IllegalStateException(ex);
                }
                return null;
            }));
            assertThat(tomada.await(30, TimeUnit.SECONDS)).isTrue();
            var venc = hilos.submit(() -> vencer(el(GRACIA_1.plusDays(1))));
            long hasta = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
            while (contar("SELECT count(*)::int FROM pg_stat_activity WHERE wait_event_type = 'Lock'") == 0) {
                assertThat(System.nanoTime()).isLessThan(hasta);
                Thread.onSpinWait();
            }
            soltar.countDown();
            pago.get(30, TimeUnit.SECONDS);
            enMora = venc.get(30, TimeUnit.SECONDS);
        } finally {
            hilos.shutdownNow();
        }
        assertThat(enMora).isZero();
        assertThat(estado(cuota)).isEqualTo("PAGADO");
        assertThat(avisosDeMora(cuota)).isZero();
        assertThat(rastros(cuota)).isZero();
        System.out.println("REV19b PAGO-CONCURRENTE | vencimiento bloqueado por candado, luego enMora=" + enMora
                + " estado=" + estado(cuota));
    }

    @Test
    @DisplayName(
            "REV19b · PAGADO_PARCIAL vencida pasa a EN_MORA sin tocar importes; una RECARGO_MORA vencida y una ANULADO no se tocan")
    void parcialSinTocarImportesYOtrosTiposNo() {
        var g = grupoConPeriodoUnoGenerado(3);
        var c = cuotasDelUno(g);
        dsl.execute(
                "UPDATE aportes.obligacion_aporte SET monto_pagado = 200.00, estado = 'PAGADO_PARCIAL' WHERE id = ?",
                c.get(0));
        dsl.execute("UPDATE aportes.obligacion_aporte SET tipo = 'RECARGO_MORA' WHERE id = ?", c.get(1));
        dsl.execute("UPDATE aportes.obligacion_aporte SET estado = 'ANULADO' WHERE id = ?", c.get(2));
        var antes = dsl.fetchOne(
                "SELECT monto_esperado, monto_pagado, monto_recargo, saldo_pendiente FROM aportes.obligacion_aporte WHERE id = ?",
                c.get(0));
        assertThat(vencer(el(GRACIA_1.plusDays(1)))).isEqualTo(1);
        var despues = dsl.fetchOne(
                "SELECT monto_esperado, monto_pagado, monto_recargo, saldo_pendiente FROM aportes.obligacion_aporte WHERE id = ?",
                c.get(0));
        assertThat(despues.intoList()).isEqualTo(antes.intoList());
        assertThat(estado(c.get(0))).isEqualTo("EN_MORA");
        assertThat(estado(c.get(1))).isEqualTo("PENDIENTE");
        assertThat(estado(c.get(2))).isEqualTo("ANULADO");
        assertThat(dsl.fetchOne(
                                "SELECT payload->>'montoPendiente' FROM aportes.evento_dominio WHERE tipo='aportes.cuota_en_mora' AND agregado_id = ?",
                                c.get(0))
                        .get(0, String.class))
                .isEqualTo(((BigDecimal) despues.get(3)).toPlainString());
        System.out.println("REV19b IMPORTES | antes=" + antes.intoList() + " despues=" + despues.intoList()
                + " | RECARGO_MORA y ANULADO intactas");
    }

    @Test
    @DisplayName(
            "REV19b · el mayor y los saldos de otros servicios no se tocan: la corrida solo escribe obligacion_aporte, bitacora y outbox")
    void soloEscribeLoSuyo() {
        grupoConPeriodoUnoGenerado(2);
        long antes = dsl.fetchOne(
                        "SELECT coalesce(sum(n_tup_ins + n_tup_upd + n_tup_del),0)::bigint FROM pg_stat_user_tables WHERE schemaname NOT IN ('aportes','comun')")
                .get(0, Long.class);
        assertThat(vencer(el(GRACIA_1.plusDays(1)))).isEqualTo(2);
        // pg_stat se actualiza al terminar la transaccion; forzamos el refresco del snapshot de estadisticas.
        dsl.execute("SELECT pg_stat_clear_snapshot()");
        long despues = dsl.fetchOne(
                        "SELECT coalesce(sum(n_tup_ins + n_tup_upd + n_tup_del),0)::bigint FROM pg_stat_user_tables WHERE schemaname NOT IN ('aportes','comun')")
                .get(0, Long.class);
        assertThat(despues).isEqualTo(antes);
        System.out.println(
                "REV19b ALCANCE | escrituras fuera de aportes/comun durante la corrida: " + (despues - antes));
    }
}
