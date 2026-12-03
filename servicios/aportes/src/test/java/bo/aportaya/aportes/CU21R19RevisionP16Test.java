package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.aportes.aplicacion.CU21AbrirCuotaDelPeriodo;
import bo.aportaya.aportes.aplicacion.CalendarioDelPeriodo;
import bo.aportaya.aportes.aplicacion.MoraDeCuotasVencidas;
import bo.aportaya.aportes.infraestructura.AuditoriaRepositorio;
import bo.aportaya.aportes.infraestructura.MoraAlAbrirRepositorio;
import bo.aportaya.aportes.infraestructura.MoraAlAbrirRepositorio.PasadaAMora;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.jooq.DSLContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * REV-19 (revision independiente de EJEC-19, P-16). Pruebas de la revisora, no del ejecutor: intentan romper la mora al
 * abrir con el calendario que genera {@code grupos} de verdad, con un fallo inyectado dentro de la transaccion y con un pago
 * que compite por la misma cuota. Datos sinteticos, Postgres real, rol {@code svc_aportes}.
 */
class CU21R19RevisionP16Test extends BaseDeMoraAlAbrir {

    // Calendario como lo escribe grupos (CalendarioDelGrupoRepositorio.generar): MENSUAL desde el 1 de junio,
    // dias_gracia = 3 (CreacionRepositorio fija 3). Periodo n: limite = inicio + n meses - 1 dia; gracia = limite + 3;
    // el periodo n+1 empieza (y AperturaDePeriodos lo abre) el dia siguiente al limite del n.
    static final LocalDate R_LIMITE_1 = LocalDate.of(2026, 6, 30);
    static final LocalDate R_GRACIA_1 = R_LIMITE_1.plusDays(3);
    static final LocalDate R_INICIO_2 = LocalDate.of(2026, 7, 1);
    static final LocalDate R_LIMITE_2 = LocalDate.of(2026, 7, 31);
    static final LocalDate R_GRACIA_2 = R_LIMITE_2.plusDays(3);
    static final LocalDate R_INICIO_3 = LocalDate.of(2026, 8, 1);
    static final LocalDate R_LIMITE_3 = LocalDate.of(2026, 8, 31);
    static final LocalDate R_GRACIA_3 = R_LIMITE_3.plusDays(3);

    private UUID periodoEnGrupos(
            UUID grupoId, int numero, LocalDate inicio, LocalDate limite, LocalDate gracia, int c) {
        UUID id = UUID.randomUUID();
        dsl.execute(
                """
                INSERT INTO grupos.periodo (id, grupo_id, numero, fecha_inicio, fecha_limite_pago, fecha_fin_gracia, fecha_entrega_prevista, estado, monto_objetivo, monto_recaudado, cupos_morosos) VALUES (?, ?, ?, ?, ?, ?, ?, 'ABIERTO', ?, 0, 0)
                """,
                id,
                grupoId,
                (short) numero,
                inicio,
                limite,
                gracia,
                gracia.plusDays(1),
                500 * c);
        return id;
    }

    @Test
    @DisplayName(
            "R19-01 · Dado el calendario real de grupos (gracia 3 dias) y la cuota del periodo 1 impaga · Cuando se "
                    + "abre el periodo 2 el dia en que empieza · Entonces HOY la cuota NO pasa a EN_MORA (sigue PENDIENTE); recien "
                    + "pasa al abrir el periodo 3, un mes despues")
    void calendarioRealLaMoraLlegaUnPeriodoTarde() {
        var p = fixtura.periodoAbierto(1, R_LIMITE_1, R_GRACIA_1);
        procesar(evento(periodo(p, p.periodoId(), 1, R_LIMITE_1, R_GRACIA_1)), el(R_LIMITE_1.minusDays(29)));
        UUID cuota1 = dsl.fetchOne("SELECT id FROM aportes.obligacion_aporte WHERE periodo_id = ?", p.periodoId())
                .get(0, UUID.class);
        UUID p2 = periodoEnGrupos(p.grupoId(), 2, R_INICIO_2, R_LIMITE_2, R_GRACIA_2, 1);
        UUID p3 = periodoEnGrupos(p.grupoId(), 3, R_INICIO_3, R_LIMITE_3, R_GRACIA_3, 1);

        // Apertura del periodo 2 el dia de su fecha_inicio (lo que hace AperturaDePeriodos.abrirLosDeHoy).
        var salida2 = procesar(evento(periodo(p, p2, 2, R_LIMITE_2, R_GRACIA_2)), el(R_INICIO_2));
        assertThat(salida2.creadas()).isEqualTo(1);
        assertThat(salida2.enMora()).isZero();
        assertThat(estado(cuota1)).isEqualTo("PENDIENTE");
        assertThat(avisosDeMora(cuota1)).isZero();

        // Recien la apertura del periodo 3 la pasa a mora, 29 dias despues de vencida la gracia.
        var salida3 = procesar(evento(periodo(p, p3, 3, R_LIMITE_3, R_GRACIA_3)), el(R_INICIO_3));
        assertThat(salida3.enMora()).isEqualTo(1);
        assertThat(estado(cuota1)).isEqualTo("EN_MORA");
        assertThat(dsl.fetchOne(
                                """
                                SELECT (payload->>'diasMora')::int FROM aportes.evento_dominio WHERE tipo = 'aportes.cuota_en_mora' AND agregado_id = ?
                                """,
                                cuota1)
                        .get(0, Integer.class))
                .isEqualTo(29);
    }

    @Test
    @DisplayName(
            "Dada una cuota del periodo 1 vencida e impaga · Cuando la mora falla DESPUES de su UPDATE dentro de la "
                    + "apertura del periodo 2 · Entonces no queda ni la marca del evento, ni las cuotas del 2, ni la mora, ni el aviso")
    void falloDentroDeLaMoraRevierteTodo() {
        var g = grupoConPeriodoUnoGenerado(2);
        var cuotas = cuotasDelUno(g);
        var e = evento(g.dos());
        var rompe =
                new MoraDeCuotasVencidas(
                        new MoraAlAbrirRepositorio(), new AuditoriaRepositorio(), new Outbox("aportes"), el(HOY)) {
                    @Override
                    public List<PasadaAMora> alAbrir(DSLContext d, CalendarioDelPeriodo.Periodo abierto, UUID corr) {
                        var pasadas = super.alAbrir(d, abierto, corr);
                        assertThat(pasadas).hasSize(2);
                        throw new IllegalStateException("fallo inyectado por REV-19 despues del UPDATE y del outbox");
                    }
                };

        assertThatThrownBy(() -> transaccion.execute(t -> {
                    dsl.execute("SET LOCAL ROLE svc_aportes");
                    return new CU21AbrirCuotaDelPeriodo(new Datos(dsl), consumidos, generador(), rompe).procesar(e);
                }))
                .hasMessageContaining("fallo inyectado");

        assertThat(cuotas).allSatisfy(id -> {
            assertThat(estado(id)).isEqualTo("PENDIENTE");
            assertThat(rastros(id)).isZero();
            assertThat(avisosDeMora(id)).isZero();
        });
        assertThat(cuotasDe(g.periodo2())).isZero();
        assertThat(contar("SELECT count(*)::int FROM aportes.evento_consumido WHERE id_evento = ?", e.eventoId()))
                .isZero();

        // Y el reintento del MISMO evento (el broker lo vuelve a entregar) hace todo una sola vez.
        var reintento = procesar(e);
        assertThat(reintento.creadas()).isEqualTo(2);
        assertThat(reintento.enMora()).isEqualTo(2);
        assertThat(cuotas).allSatisfy(id -> assertThat(avisosDeMora(id)).isEqualTo(1));
    }

    @Test
    @DisplayName(
            "Dada una cuota vencida que se esta pagando (fila tomada por el pago) · Cuando la apertura del periodo 2 "
                    + "llega a la vez · Entonces espera, ve la cuota PAGADO y no la pasa a mora ni avisa")
    void pagoYAperturaALaVez() throws Exception {
        var g = grupoConPeriodoUnoGenerado(1);
        UUID cuota = cuotasDelUno(g).get(0);
        var tomada = new CountDownLatch(1);
        var soltar = new CountDownLatch(1);
        var hilos = Executors.newFixedThreadPool(2);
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
            var apertura = hilos.submit(() -> procesar(evento(g.dos())));
            // Se espera por condicion: que haya un backend bloqueado por un candado de fila.
            long hasta = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
            while (contar("SELECT count(*)::int FROM pg_stat_activity WHERE wait_event_type = 'Lock'") == 0) {
                assertThat(System.nanoTime()).isLessThan(hasta);
                Thread.onSpinWait();
            }
            soltar.countDown();
            pago.get(30, TimeUnit.SECONDS);
            var salida = apertura.get(30, TimeUnit.SECONDS);
            assertThat(salida.enMora()).isZero();
            assertThat(salida.creadas()).isEqualTo(1);
        } finally {
            hilos.shutdownNow();
        }
        assertThat(estado(cuota)).isEqualTo("PAGADO");
        assertThat(avisosDeMora(cuota)).isZero();
        assertThat(rastros(cuota)).isZero();
    }
}
