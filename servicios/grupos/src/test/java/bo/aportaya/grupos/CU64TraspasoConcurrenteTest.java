package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.grupos.aplicacion.CU64TraspasarCupo.EntradaTraspaso;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import java.util.function.BooleanSupplier;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

/**
 * R11H9-02 (REV-11, Alta) · Dos traspasos simultáneos del MISMO cupo con DOS acuerdos aprobados distintos. Antes pasaban
 * los dos (cada uno bloqueaba solo su acuerdo): dos filas en {@code traspaso_cupo}, un entrante ACTIVO sin cupo y dos
 * {@code turnos_asignados} para el mismo turno. Ahora el cupo se bloquea y el UPDATE exige que siga siendo del saliente:
 * gana uno y el otro recibe AP-CU64-06 (quien llama ya no es el titular). Concurrencia real contra Postgres: dos hilos,
 * dos conexiones, un pestillo para soltarlos a la vez. Datos sintéticos.
 */
class CU64TraspasoConcurrenteTest extends BaseDeCU64 {

    private static final Duration TOPE = Duration.ofSeconds(30);

    private UUID acuerdoAprobado(UUID grupo, UUID cupo, UUID entrante) {
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO grupos.acuerdo
                    (id, grupo_id, tipo, descripcion, propuesto_por, quorum_requerido, votos_a_favor,
                     votos_en_contra, abstenciones, estado, referencia_afectada_id, entrante_participante_id,
                     abierto_en, cierra_en)
                VALUES (?, ?, 'ADMISION_REEMPLAZO', 'traspaso concurrente', ?, 0.600, 3, 0, 0, 'APROBADO', ?, ?,
                        now() - interval '2 days', now() - interval '1 day')
                """,
                id,
                grupo,
                fixtura.usuario(),
                cupo,
                entrante);
        return id;
    }

    private String intento(CountDownLatch listo, Escenario e, UUID entrante, UUID acuerdo, Optional<UUID> quienLlama)
            throws InterruptedException {
        listo.await();
        try {
            transaccion.execute(t -> traspasar.ejecutar(
                    new EntradaTraspaso(
                            e.cupo(),
                            entrante,
                            "Me mudo a otra ciudad",
                            true,
                            "COMPLETO",
                            kycMinimoDe(e.grupo()),
                            100,
                            0,
                            false,
                            true,
                            Optional.of(acuerdo),
                            Optional.of(e.grupo()),
                            quienLlama),
                    contexto()));
            return "TRASPASADO";
        } catch (ErrorDeNegocio error) {
            return error.codigo().toString();
        }
    }

    private List<String> carrera(Escenario e, UUID x, UUID ax, UUID y, UUID ay, Optional<UUID> quienLlama)
            throws Exception {
        var listo = new CountDownLatch(1);
        var hilos = Executors.newFixedThreadPool(2);
        try {
            var fx = hilos.submit(() -> intento(listo, e, x, ax, quienLlama));
            var fy = hilos.submit(() -> intento(listo, e, y, ay, quienLlama));
            listo.countDown();
            return List.of(fx.get(30, TimeUnit.SECONDS), fy.get(30, TimeUnit.SECONDS));
        } finally {
            hilos.shutdownNow();
        }
    }

    private int republicacionesDelCupo(UUID grupo, UUID cupo) {
        return dsl.fetchOne(
                        """
                        SELECT count(*) FROM grupos.evento_dominio e, jsonb_array_elements(e.payload -> 'turnos') t
                         WHERE e.agregado_id = ? AND e.tipo = 'grupos.turnos_asignados'
                           AND (t ->> 'cupoId')::uuid = ?
                        """,
                        grupo,
                        cupo)
                .get(0, Integer.class);
    }

    @RepeatedTest(5)
    @DisplayName(
            "Dado un cupo con dos acuerdos aprobados para X y para Y · Cuando su titular dispara los dos traspasos "
                    + "a la vez · Entonces gana uno, el otro recibe AP-CU64-06 · Y queda 1 traspaso, 1 republicación y el "
                    + "perdedor sigue sin cupo")
    void dosAcuerdosDistintosEnParalelo() throws Exception {
        Escenario e = escenarioConTurno();
        UUID x = e.entrante();
        UUID y = fixtura.participanteSuelto(e.grupo());
        UUID ax = acuerdoAprobado(e.grupo(), e.cupo(), x);
        UUID ay = acuerdoAprobado(e.grupo(), e.cupo(), y);

        List<String> resultados = carrera(e, x, ax, y, ay, Optional.of(e.saliente()));

        assertThat(resultados).containsExactlyInAnyOrder("TRASPASADO", "AP-CU64-06");
        UUID ganador = resultados.get(0).equals("TRASPASADO") ? x : y;
        UUID perdedor = ganador.equals(x) ? y : x;
        assertThat(dsl.fetchCount(
                        DSL.table("grupos.traspaso_cupo"), DSL.field("cupo_id").eq(e.cupo())))
                .isEqualTo(1);
        assertThat(titularDelCupo(e.cupo())).isEqualTo(ganador);
        assertThat(estadoDelParticipante(ganador)).isEqualTo("ACTIVO");
        assertThat(estadoDelParticipante(perdedor)).isNotEqualTo("ACTIVO");
        assertThat(estadoDelParticipante(e.saliente())).isEqualTo("RETIRADO");
        assertThat(republicacionesDelCupo(e.grupo(), e.cupo())).isEqualTo(1);
        // El acuerdo del perdedor no se gasta: el rechazo deshace todo, incluida la marca EJECUTADO.
        UUID acuerdoPerdedor = ganador.equals(x) ? ay : ax;
        assertThat(dsl.fetchValue("SELECT estado FROM grupos.acuerdo WHERE id = ?", acuerdoPerdedor))
                .isEqualTo("APROBADO");
    }

    @Test
    @DisplayName("concurrencia sin titular que comprobar (CU-66): el perdedor recibe AP-CU64-01 y el cupo queda con el "
            + "ganador")
    void sinTitularQueComprobar() throws Exception {
        Escenario e = escenarioConTurno();
        UUID x = e.entrante();
        UUID y = fixtura.participanteSuelto(e.grupo());
        UUID ax = acuerdoAprobado(e.grupo(), e.cupo(), x);
        UUID ay = acuerdoAprobado(e.grupo(), e.cupo(), y);

        List<String> resultados = carrera(e, x, ax, y, ay, Optional.empty());

        assertThat(resultados).containsExactlyInAnyOrder("TRASPASADO", "AP-CU64-01");
        assertThat(dsl.fetchCount(
                        DSL.table("grupos.traspaso_cupo"), DSL.field("cupo_id").eq(e.cupo())))
                .isEqualTo(1);
        assertThat(republicacionesDelCupo(e.grupo(), e.cupo())).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza el segundo traspaso hecho después del primero: con su acuerdo todavía APROBADO, recibe "
            + "AP-CU64-06 porque el saliente ya no es titular")
    void secuencialTambienSeRechaza() throws Exception {
        Escenario e = escenarioConTurno();
        UUID x = e.entrante();
        UUID y = fixtura.participanteSuelto(e.grupo());
        UUID ax = acuerdoAprobado(e.grupo(), e.cupo(), x);
        UUID ay = acuerdoAprobado(e.grupo(), e.cupo(), y);
        var listo = new CountDownLatch(0);

        assertThat(intento(listo, e, x, ax, Optional.of(e.saliente()))).isEqualTo("TRASPASADO");
        assertThat(intento(listo, e, y, ay, Optional.of(e.saliente()))).isEqualTo("AP-CU64-06");

        assertThat(titularDelCupo(e.cupo())).isEqualTo(x);
        assertThat(republicacionesDelCupo(e.grupo(), e.cupo())).isEqualTo(1);
    }

    @Test
    @DisplayName("concurrencia · MISMO acuerdo, los dos leen antes del commit: el segundo espera el bloqueo del cupo y "
            + "recibe el mismo traspaso; queda 1 traspaso")
    void mismoAcuerdoSeCruzan() throws Exception {
        Escenario e = escenarioConTurno();
        UUID ax = acuerdoAprobado(e.grupo(), e.cupo(), e.entrante());
        var pids = new ConcurrentLinkedQueue<Integer>();
        var hilos = Executors.newFixedThreadPool(3);
        try {
            // Un tercero tiene el cupo bloqueado: los dos pedidos leen el cupo y el acuerdo sin el commit del otro y
            // quedan esperando en bloquearCupo. Se suelta recien cuando Postgres dice que los dos esperan un candado.
            var bloqueado = new CountDownLatch(1);
            var soltar = new CountDownLatch(1);
            var tercero = hilos.submit(() -> transaccion.execute(t -> {
                dsl.execute("SELECT 1 FROM grupos.cupo WHERE id = ? FOR UPDATE", e.cupo());
                bloqueado.countDown();
                esperar(soltar);
                return null;
            }));
            esperar(bloqueado);
            var a = hilos.submit(() -> intentoConPid(e, ax, pids));
            var b = hilos.submit(() -> intentoConPid(e, ax, pids));
            hastaQue(() -> pids.size() == 2 && esperandoCandado(pids) == 2);
            soltar.countDown();
            tercero.get(30, TimeUnit.SECONDS);

            assertThat(List.of(a.get(30, TimeUnit.SECONDS), b.get(30, TimeUnit.SECONDS)))
                    .containsExactly("TRASPASADO", "TRASPASADO");
        } finally {
            hilos.shutdownNow();
        }
        assertThat(dsl.fetchCount(
                        DSL.table("grupos.traspaso_cupo"), DSL.field("cupo_id").eq(e.cupo())))
                .isEqualTo(1);
        assertThat(titularDelCupo(e.cupo())).isEqualTo(e.entrante());
        assertThat(republicacionesDelCupo(e.grupo(), e.cupo())).isEqualTo(1);
    }

    @Test
    @DisplayName("idempotente · MISMO acuerdo, el segundo llega despues del commit del primero: devuelve el mismo "
            + "traspaso (no AP-CU64-06); queda 1 traspaso y 1 republicacion")
    void mismoAcuerdoLlegaDespues() throws Exception {
        Escenario e = escenarioConTurno();
        UUID ax = acuerdoAprobado(e.grupo(), e.cupo(), e.entrante());
        var listo = new CountDownLatch(0);

        assertThat(intento(listo, e, e.entrante(), ax, Optional.of(e.saliente())))
                .isEqualTo("TRASPASADO");
        assertThat(intento(listo, e, e.entrante(), ax, Optional.of(e.saliente())))
                .isEqualTo("TRASPASADO");

        assertThat(dsl.fetchCount(
                        DSL.table("grupos.traspaso_cupo"), DSL.field("cupo_id").eq(e.cupo())))
                .isEqualTo(1);
        assertThat(titularDelCupo(e.cupo())).isEqualTo(e.entrante());
        assertThat(republicacionesDelCupo(e.grupo(), e.cupo())).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza · MISMO acuerdo ya usado, pedido por quien NO traspaso ni tiene el cupo: AP-CU64-06; el "
            + "reintento idempotente es solo del saliente")
    void mismoAcuerdoPorOtroEsRechazado() throws Exception {
        Escenario e = escenarioConTurno();
        UUID ax = acuerdoAprobado(e.grupo(), e.cupo(), e.entrante());
        var listo = new CountDownLatch(0);

        assertThat(intento(listo, e, e.entrante(), ax, Optional.of(e.saliente())))
                .isEqualTo("TRASPASADO");
        assertThat(intento(listo, e, e.entrante(), ax, Optional.of(UUID.randomUUID())))
                .isEqualTo("AP-CU64-06");

        assertThat(dsl.fetchCount(
                        DSL.table("grupos.traspaso_cupo"), DSL.field("cupo_id").eq(e.cupo())))
                .isEqualTo(1);
    }

    /** El intento del titular, anotando el pid de su conexion para esperar por condicion en pg_stat_activity. */
    private String intentoConPid(Escenario e, UUID acuerdo, ConcurrentLinkedQueue<Integer> pids) {
        try {
            transaccion.execute(t -> {
                pids.add(dsl.fetchOne("SELECT pg_backend_pid()").get(0, Integer.class));
                return traspasar.ejecutar(
                        new EntradaTraspaso(
                                e.cupo(),
                                e.entrante(),
                                "Me mudo a otra ciudad",
                                true,
                                "COMPLETO",
                                kycMinimoDe(e.grupo()),
                                100,
                                0,
                                false,
                                true,
                                Optional.of(acuerdo),
                                Optional.of(e.grupo()),
                                Optional.of(e.saliente())),
                        contexto());
            });
            return "TRASPASADO";
        } catch (ErrorDeNegocio error) {
            return error.codigo().toString();
        }
    }

    private int esperandoCandado(ConcurrentLinkedQueue<Integer> pids) {
        var lista = new ArrayList<>(pids);
        return dslFixtura
                .fetchOne(
                        "SELECT count(*)::int FROM pg_stat_activity WHERE pid IN (?, ?) AND wait_event_type = 'Lock'",
                        lista.get(0),
                        lista.get(1))
                .get(0, Integer.class);
    }

    private static void esperar(CountDownLatch latch) {
        try {
            if (!latch.await(TOPE.toSeconds(), TimeUnit.SECONDS)) {
                throw new IllegalStateException("la otra transaccion no llego a su punto en " + TOPE);
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(ex);
        }
    }

    /** Espera por condicion con tope; no es una espera por tiempo fijo. */
    private static void hastaQue(BooleanSupplier condicion) {
        Instant limite = Instant.now().plus(TOPE);
        while (!condicion.getAsBoolean()) {
            if (Instant.now().isAfter(limite)) {
                throw new IllegalStateException("la condicion no se cumplio en " + TOPE);
            }
            LockSupport.parkNanos(Duration.ofMillis(20).toNanos());
        }
    }
}
