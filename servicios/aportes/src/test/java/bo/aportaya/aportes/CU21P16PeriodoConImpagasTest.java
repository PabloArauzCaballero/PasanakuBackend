package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.aportes.aplicacion.CU21AbrirCuotaDelPeriodo;
import bo.aportaya.aportes.aplicacion.CU21AbrirCuotaDelPeriodo.PeriodoAbierto;
import bo.aportaya.aportes.aplicacion.CU21AbrirCuotaDelPeriodo.Resultado;
import bo.aportaya.aportes.aplicacion.CalendarioDelPeriodo;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * P-16 (Pablo, 2026-12-03; origen REV-8 R8-04) · «se puede abrir el periodo N con cuotas del N-1 impagas; la cuota impaga
 * pasa a EN_MORA y sigue el debido proceso».
 *
 * <p>Contra PostgreSQL real con el rol de produccion ({@code SET LOCAL ROLE svc_aportes}); datos sinteticos. El reloj es
 * fijo (1 de julio de 2026, La Paz): la cuota del periodo 1 vence el 12 de junio con gracia al 15, la del periodo 2 el 10
 * de julio. Los tres niveles: correcto (todos al dia; una impaga; todas impagas; parcial), limite (gracia que vence HOY;
 * mismo evento dos veces; otro evento del mismo periodo; dos aperturas a la vez; otro grupo) e invalido (apertura sin
 * cupos: se revierte entera). Y el grupo {@code CONFORMADO} sin turnos: lo que hace {@code aportes} (no ve el grupo).
 */
class CU21P16PeriodoConImpagasTest extends BaseDeCalendario {

    private static final LocalDate LIMITE_1 = LocalDate.of(2026, 6, 12);
    private static final LocalDate GRACIA_1 = LocalDate.of(2026, 6, 15);
    private static final LocalDate LIMITE_2 = LocalDate.of(2026, 7, 10);
    private static final LocalDate GRACIA_2 = LocalDate.of(2026, 7, 13);
    private static final LocalDate HOY = LocalDate.of(2026, 7, 1);

    private static Reloj el(LocalDate dia) {
        return Reloj.fijo(dia.atTime(12, 0).atZone(Reloj.ZONA).toInstant());
    }

    private CU21AbrirCuotaDelPeriodo.Salida procesar(PeriodoAbierto e, Reloj reloj) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_aportes");
            return new CU21AbrirCuotaDelPeriodo(new Datos(dsl), consumidos, generador(), mora(reloj)).procesar(e);
        });
    }

    private CU21AbrirCuotaDelPeriodo.Salida procesar(PeriodoAbierto e) {
        return procesar(e, el(HOY));
    }

    private static PeriodoAbierto evento(CalendarioDelPeriodo.Periodo periodo) {
        return new PeriodoAbierto(UUID.randomUUID(), UUID.randomUUID(), periodo);
    }

    private static CalendarioDelPeriodo.Periodo periodo(
            FixturaDeAportes.PeriodoDePrueba p, UUID periodoId, int numero, LocalDate limite, LocalDate gracia) {
        var cupos = p.cupos().stream()
                .map(c -> new CalendarioDelPeriodo.Cupo(c.cupoId(), c.participanteId(), bob("500.00")))
                .toList();
        return new CalendarioDelPeriodo.Periodo(periodoId, p.grupoId(), numero, "ABIERTO", limite, gracia, cupos);
    }

    /** Un grupo con el periodo 1 abierto y sus cuotas generadas (todas PENDIENTE), y el periodo 2 cargado en grupos. */
    private record Grupo(FixturaDeAportes.PeriodoDePrueba p, UUID periodo2) {
        CalendarioDelPeriodo.Periodo dos() {
            return periodo(p, periodo2, 2, LIMITE_2, GRACIA_2);
        }
    }

    private Grupo grupoConPeriodoUnoGenerado(int cupos) {
        fixtura.feriado(LocalDate.of(2026, 6, 6), "Dia del Maestro - sintetico de prueba");
        var p = fixtura.periodoAbierto(cupos, LIMITE_1, GRACIA_1);
        // El periodo 1 se genera ANTES de que venza (reloj en su fecha de inicio): nada que pasar a mora todavia.
        procesar(evento(periodo(p, p.periodoId(), 1, LIMITE_1, GRACIA_1)), el(LIMITE_1.minusDays(20)));
        UUID periodo2 = UUID.randomUUID();
        dsl.execute(
                "INSERT INTO grupos.periodo (id, grupo_id, numero, fecha_inicio, fecha_limite_pago, fecha_fin_gracia,"
                        + " fecha_entrega_prevista, estado, monto_objetivo, monto_recaudado, cupos_morosos)"
                        + " VALUES (?, ?, 2, ?, ?, ?, ?, 'ABIERTO', ?, 0, 0)",
                periodo2,
                p.grupoId(),
                LIMITE_2.minusDays(20),
                LIMITE_2,
                GRACIA_2,
                GRACIA_2.plusDays(2),
                500 * cupos);
        return new Grupo(p, periodo2);
    }

    /** Las cuotas del periodo 1, en orden de cupo. */
    private List<UUID> cuotasDelUno(Grupo g) {
        List<UUID> ids = new ArrayList<>();
        for (var c : g.p().cupos()) {
            ids.add(dsl.fetchOne(
                            "SELECT id FROM aportes.obligacion_aporte WHERE periodo_id = ? AND cupo_id = ?",
                            g.p().periodoId(),
                            c.cupoId())
                    .get(0, UUID.class));
        }
        return ids;
    }

    /** Dato de prueba: la cuota ya pagada (como superusuario de la fixtura; el cobro tiene sus propias pruebas). */
    private void pagada(UUID obligacionId) {
        dsl.execute(
                "UPDATE aportes.obligacion_aporte SET monto_pagado = monto_esperado, estado = 'PAGADO' WHERE id = ?",
                obligacionId);
    }

    private String estado(UUID obligacionId) {
        return dsl.fetchOne("SELECT estado FROM aportes.obligacion_aporte WHERE id = ?", obligacionId)
                .get(0, String.class);
    }

    private int avisosDeMora(UUID obligacionId) {
        return contar(
                "SELECT count(*)::int FROM aportes.evento_dominio WHERE tipo = 'aportes.cuota_en_mora' AND agregado_id = ?",
                obligacionId);
    }

    private int avisosDeMoraDelGrupo(UUID grupoId) {
        return contar(
                "SELECT count(*)::int FROM aportes.evento_dominio WHERE tipo = 'aportes.cuota_en_mora'"
                        + " AND payload->>'grupoId' = ?",
                grupoId.toString());
    }

    private int rastros(UUID obligacionId) {
        return contar(
                "SELECT count(*)::int FROM comun.bitacora_evento WHERE entidad = 'obligacion_aporte' AND entidad_id = ?"
                        + " AND accion = 'CAMBIO_ESTADO' AND valor_nuevo->>'estado' = 'EN_MORA'",
                obligacionId);
    }

    private int cuotasDe(UUID periodoId) {
        return contar("SELECT count(*)::int FROM aportes.obligacion_aporte WHERE periodo_id = ?", periodoId);
    }

    // ---------------------------------------------------------------- correcto

    @Test
    @DisplayName("Dado un grupo con todas las cuotas del periodo 1 pagadas · Cuando se abre el periodo 2 · Entonces se "
            + "generan sus cuotas y ninguna pasa a mora ni se avisa mora")
    void todosAlDia() {
        var g = grupoConPeriodoUnoGenerado(3);
        cuotasDelUno(g).forEach(this::pagada);

        var salida = procesar(evento(g.dos()));

        assertThat(salida.resultado()).isEqualTo(Resultado.GENERADA);
        assertThat(salida.creadas()).isEqualTo(3);
        assertThat(salida.enMora()).isZero();
        assertThat(cuotasDelUno(g)).allSatisfy(id -> assertThat(estado(id)).isEqualTo("PAGADO"));
        assertThat(avisosDeMoraDelGrupo(g.p().grupoId())).isZero();
    }

    @Test
    @DisplayName("Dado un grupo con una cuota del periodo 1 vencida e impaga · Cuando se abre el periodo 2 · Entonces la "
            + "apertura procede, esa cuota pasa a EN_MORA con su rastro y un aviso cuota_en_mora para el expediente, y "
            + "las pagadas no cambian")
    void unaImpaga() {
        var g = grupoConPeriodoUnoGenerado(3);
        var cuotas = cuotasDelUno(g);
        pagada(cuotas.get(0));
        pagada(cuotas.get(1));
        UUID impaga = cuotas.get(2);

        var salida = procesar(evento(g.dos()));

        assertThat(salida.creadas()).isEqualTo(3);
        assertThat(cuotasDe(g.periodo2())).isEqualTo(3);
        assertThat(salida.enMora()).isEqualTo(1);
        assertThat(estado(impaga)).isEqualTo("EN_MORA");
        assertThat(estado(cuotas.get(0))).isEqualTo("PAGADO");
        assertThat(estado(cuotas.get(1))).isEqualTo("PAGADO");
        assertThat(rastros(impaga)).isEqualTo(1);
        assertThat(avisosDeMora(impaga)).isEqualTo(1);
        assertThat(avisosDeMoraDelGrupo(g.p().grupoId())).isEqualTo(1);

        var aviso = dsl.fetchOne(
                "SELECT payload->>'participanteId', payload->>'periodoId', payload->>'periodoAbiertoId',"
                        + " payload->>'montoPendiente', payload->>'moneda', (payload->>'diasMora')::int,"
                        + " payload->>'origenDeteccion' FROM aportes.evento_dominio"
                        + " WHERE tipo = 'aportes.cuota_en_mora' AND agregado_id = ?",
                impaga);
        LocalDate finDeGracia = dsl.fetchOne(
                        "SELECT fecha_fin_gracia FROM aportes.obligacion_aporte WHERE id = ?", impaga)
                .get(0, LocalDate.class);
        assertThat(aviso.get(0, String.class)).isEqualTo(g.p().cupos().get(2).participanteId().toString());
        assertThat(aviso.get(1, String.class)).isEqualTo(g.p().periodoId().toString());
        assertThat(aviso.get(2, String.class)).isEqualTo(g.periodo2().toString());
        assertThat(aviso.get(3, String.class)).isEqualTo("500.00");
        assertThat(aviso.get(4, String.class)).isEqualTo("BOB");
        assertThat(aviso.get(5, Integer.class)).isEqualTo((int) ChronoUnit.DAYS.between(finDeGracia, HOY));
        assertThat(aviso.get(6, String.class)).isEqualTo("AUTOMATICO_VENCIMIENTO");
    }

    @Test
    @DisplayName("Dado un grupo con todas las cuotas del periodo 1 vencidas e impagas · Cuando se abre el periodo 2 · "
            + "Entonces la apertura procede y las tres pasan a EN_MORA, cada una con un rastro y un aviso")
    void todasImpagas() {
        var g = grupoConPeriodoUnoGenerado(3);

        var salida = procesar(evento(g.dos()));

        assertThat(salida.creadas()).isEqualTo(3);
        assertThat(salida.enMora()).isEqualTo(3);
        assertThat(cuotasDelUno(g)).allSatisfy(id -> {
            assertThat(estado(id)).isEqualTo("EN_MORA");
            assertThat(rastros(id)).isEqualTo(1);
            assertThat(avisosDeMora(id)).isEqualTo(1);
        });
        // Las del periodo 2 nacen PENDIENTE: la mora es de las anteriores, no de las que se acaban de abrir.
        assertThat(contar(
                        "SELECT count(*)::int FROM aportes.obligacion_aporte WHERE periodo_id = ? AND estado = 'PENDIENTE'",
                        g.periodo2()))
                .isEqualTo(3);
    }

    @Test
    @DisplayName("Dado una cuota del periodo 1 pagada en parte y vencida · Cuando se abre el periodo 2 · Entonces pasa a "
            + "EN_MORA sin tocar ningun importe y el aviso lleva lo que falta")
    void parcialPasaAMoraSinTocarImportes() {
        var g = grupoConPeriodoUnoGenerado(1);
        UUID cuota = cuotasDelUno(g).get(0);
        dsl.execute(
                "UPDATE aportes.obligacion_aporte SET monto_pagado = 200.00, estado = 'PAGADO_PARCIAL' WHERE id = ?",
                cuota);

        procesar(evento(g.dos()));

        assertThat(estado(cuota)).isEqualTo("EN_MORA");
        var importes = dsl.fetchOne(
                "SELECT monto_esperado::text, monto_pagado::text, monto_recargo::text, saldo_pendiente::text"
                        + " FROM aportes.obligacion_aporte WHERE id = ?",
                cuota);
        assertThat(importes.get(0, String.class)).isEqualTo("500.00");
        assertThat(importes.get(1, String.class)).isEqualTo("200.00");
        assertThat(importes.get(2, String.class)).isEqualTo("0.00");
        assertThat(importes.get(3, String.class)).isEqualTo("300.00");
        assertThat(dsl.fetchOne(
                                "SELECT payload->>'montoPendiente' FROM aportes.evento_dominio"
                                        + " WHERE tipo = 'aportes.cuota_en_mora' AND agregado_id = ?",
                                cuota)
                        .get(0, String.class))
                .isEqualTo("300.00");
    }

    // ---------------------------------------------------------------- limite

    @Test
    @DisplayName("Dado una cuota del periodo 1 impaga cuya gracia vence HOY · Cuando se abre el periodo 2 · Entonces "
            + "sigue PENDIENTE: todavia no esta vencida")
    void graciaQueVenceHoyNoEsMora() {
        var g = grupoConPeriodoUnoGenerado(1);
        UUID cuota = cuotasDelUno(g).get(0);
        LocalDate finDeGracia = dsl.fetchOne(
                        "SELECT fecha_fin_gracia FROM aportes.obligacion_aporte WHERE id = ?", cuota)
                .get(0, LocalDate.class);

        var salida = procesar(evento(g.dos()), el(finDeGracia));

        assertThat(salida.creadas()).isEqualTo(1);
        assertThat(salida.enMora()).isZero();
        assertThat(estado(cuota)).isEqualTo("PENDIENTE");
        assertThat(avisosDeMora(cuota)).isZero();
    }

    @Test
    @DisplayName("Dado una apertura ya procesada · Cuando el mismo aviso llega otra vez (reintento) · Entonces no cambia "
            + "nada: ni otra cuota, ni otro rastro, ni otro aviso de mora")
    void reintentoDelMismoEvento() {
        var g = grupoConPeriodoUnoGenerado(2);
        var e = evento(g.dos());
        procesar(e);

        var segunda = procesar(e);

        assertThat(segunda.resultado()).isEqualTo(Resultado.DUPLICADO);
        assertThat(segunda.enMora()).isZero();
        assertThat(cuotasDe(g.periodo2())).isEqualTo(2);
        assertThat(cuotasDelUno(g)).allSatisfy(id -> {
            assertThat(estado(id)).isEqualTo("EN_MORA");
            assertThat(rastros(id)).isEqualTo(1);
            assertThat(avisosDeMora(id)).isEqualTo(1);
        });
    }

    @Test
    @DisplayName("Dado una apertura ya procesada · Cuando el mismo periodo llega reabierto con otro id de evento · "
            + "Entonces se procesa sin crear cuotas ni volver a pasar a mora ni avisar de nuevo")
    void reaperturaConOtroEvento() {
        var g = grupoConPeriodoUnoGenerado(2);
        procesar(evento(g.dos()));

        var reapertura = procesar(evento(g.dos()));

        assertThat(reapertura.resultado()).isEqualTo(Resultado.GENERADA);
        assertThat(reapertura.creadas()).isZero();
        assertThat(reapertura.enMora()).isZero();
        assertThat(avisosDeMoraDelGrupo(g.p().grupoId())).isEqualTo(2);
        assertThat(cuotasDelUno(g)).allSatisfy(id -> assertThat(rastros(id)).isEqualTo(1));
    }

    @Test
    @DisplayName("Dado dos aperturas del mismo periodo procesadas a la vez con distinto id · Cuando terminan · Entonces "
            + "cada cuota impaga paso a mora UNA vez, con un rastro y un aviso, y el periodo 2 tiene una cuota por cupo")
    void dosAperturasConcurrentes() throws Exception {
        var g = grupoConPeriodoUnoGenerado(3);
        int rondas = 2;
        ExecutorService hilos = Executors.newFixedThreadPool(rondas);
        try {
            var barrera = new CyclicBarrier(rondas);
            List<Future<CU21AbrirCuotaDelPeriodo.Salida>> salidas = new ArrayList<>();
            for (int i = 0; i < rondas; i++) {
                salidas.add(hilos.submit(() -> {
                    barrera.await(10, TimeUnit.SECONDS);
                    return procesar(evento(g.dos()));
                }));
            }
            int enMora = 0;
            int creadas = 0;
            for (var s : salidas) {
                var salida = s.get(60, TimeUnit.SECONDS);
                enMora += salida.enMora();
                creadas += salida.creadas();
            }
            assertThat(enMora).isEqualTo(3);
            assertThat(creadas).isEqualTo(3);
        } finally {
            hilos.shutdownNow();
        }
        assertThat(cuotasDe(g.periodo2())).isEqualTo(3);
        assertThat(avisosDeMoraDelGrupo(g.p().grupoId())).isEqualTo(3);
        assertThat(cuotasDelUno(g)).allSatisfy(id -> {
            assertThat(estado(id)).isEqualTo("EN_MORA");
            assertThat(rastros(id)).isEqualTo(1);
        });
    }

    @Test
    @DisplayName("Dado otro grupo con una cuota vencida e impaga · Cuando se abre el periodo 2 de este grupo · Entonces "
            + "la cuota del otro grupo no se toca")
    void otroGrupoNoSeToca() {
        var ajeno = grupoConPeriodoUnoGenerado(1);
        UUID cuotaAjena = cuotasDelUno(ajeno).get(0);
        var g = grupoConPeriodoUnoGenerado(1);

        procesar(evento(g.dos()));

        assertThat(estado(cuotaAjena)).isEqualTo("PENDIENTE");
        assertThat(avisosDeMora(cuotaAjena)).isZero();
        assertThat(estado(cuotasDelUno(g).get(0))).isEqualTo("EN_MORA");
    }

    // ---------------------------------------------------------------- invalido y grupo sin turnos

    @Test
    @DisplayName("Dado una apertura del periodo 2 que llega sin cupos · Cuando se procesa · Entonces se rechaza entera: "
            + "la cuota impaga del periodo 1 sigue PENDIENTE y no queda aviso de mora")
    void aperturaInvalidaNoDejaMoraAMedias() {
        var g = grupoConPeriodoUnoGenerado(1);
        UUID cuota = cuotasDelUno(g).get(0);
        var sinCupos = new CalendarioDelPeriodo.Periodo(
                g.periodo2(), g.p().grupoId(), 2, "ABIERTO", LIMITE_2, GRACIA_2, List.of());

        assertThatThrownBy(() -> procesar(evento(sinCupos))).isInstanceOf(ErrorDeNegocio.class);

        assertThat(estado(cuota)).isEqualTo("PENDIENTE");
        assertThat(avisosDeMora(cuota)).isZero();
        assertThat(rastros(cuota)).isZero();
    }

    @Test
    @DisplayName("Dado un grupo CONFORMADO (sin turnos sorteados) cuyo periodo 2 llega abierto · Cuando aportes lo "
            + "procesa · Entonces genera las cuotas y pasa a mora igual: aportes no ve el estado del grupo; frenarlo es "
            + "de grupos (anotado en el REPORTE)")
    void grupoConformadoSinTurnos() {
        var g = grupoConPeriodoUnoGenerado(2);
        dsl.execute("UPDATE grupos.grupo SET estado = 'CONFORMADO' WHERE id = ?", g.p().grupoId());

        var salida = procesar(evento(g.dos()));

        assertThat(salida.resultado()).isEqualTo(Resultado.GENERADA);
        assertThat(salida.creadas()).isEqualTo(2);
        assertThat(salida.enMora()).isEqualTo(2);
    }
}
