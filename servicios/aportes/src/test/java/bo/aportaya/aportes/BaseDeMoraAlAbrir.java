package bo.aportaya.aportes;

import bo.aportaya.aportes.aplicacion.CU21AbrirCuotaDelPeriodo;
import bo.aportaya.aportes.aplicacion.CU21AbrirCuotaDelPeriodo.PeriodoAbierto;
import bo.aportaya.aportes.aplicacion.CalendarioDelPeriodo;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;

/**
 * P-16 (Pablo, 2026-12-03; origen REV-8 R8-04) · el armado comun de las pruebas de «abrir el periodo N con cuotas del N-1
 * impagas». Contra PostgreSQL real con el rol de produccion ({@code SET LOCAL ROLE svc_aportes}); datos sinteticos. Reloj
 * fijo (1 de julio de 2026, La Paz): la cuota del periodo 1 vence el 12 de junio con gracia al 15, la del periodo 2 el 10
 * de julio.
 */
abstract class BaseDeMoraAlAbrir extends BaseDeCalendario {

    static final LocalDate LIMITE_1 = LocalDate.of(2026, 6, 12);
    static final LocalDate GRACIA_1 = LocalDate.of(2026, 6, 15);
    static final LocalDate LIMITE_2 = LocalDate.of(2026, 7, 10);
    static final LocalDate GRACIA_2 = LocalDate.of(2026, 7, 13);
    static final LocalDate HOY = LocalDate.of(2026, 7, 1);

    /**
     * Sin calendario de feriados del año no se calcula ningun vencimiento. Cada prueba lo carga (idempotente): antes, las
     * que no usaban {@link #grupoConPeriodoUnoGenerado} dependian de que otra lo hubiera cargado (orden de ejecucion).
     */
    @BeforeEach
    void conFeriadosDelAnio() {
        fixtura.feriado(LocalDate.of(2026, 6, 6), "Dia del Maestro - sintetico de prueba");
    }

    static Reloj el(LocalDate dia) {
        return Reloj.fijo(dia.atTime(12, 0).atZone(Reloj.ZONA).toInstant());
    }

    CU21AbrirCuotaDelPeriodo.Salida procesar(PeriodoAbierto e, Reloj reloj) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_aportes");
            return new CU21AbrirCuotaDelPeriodo(new Datos(dsl), consumidos, generador(), mora(reloj), retirados(reloj))
                    .procesar(e);
        });
    }

    /**
     * R19-01 · una corrida del vencimiento diario con el reloj dado, como la hace el trabajo: contexto de sistema, rol de
     * produccion, su propia transaccion. Devuelve cuantas cuotas paso a {@code EN_MORA}.
     */
    int vencer(Reloj reloj) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_aportes");
            var ctx = ContextoSesion.deSistema(
                    UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
            return new Datos(dsl)
                    .conContexto(ctx, d -> mora(reloj).alVencer(d, UUID.randomUUID()))
                    .size();
        });
    }

    CU21AbrirCuotaDelPeriodo.Salida procesar(PeriodoAbierto e) {
        return procesar(e, el(HOY));
    }

    static PeriodoAbierto evento(CalendarioDelPeriodo.Periodo periodo) {
        return new PeriodoAbierto(UUID.randomUUID(), UUID.randomUUID(), periodo);
    }

    static CalendarioDelPeriodo.Periodo periodo(
            FixturaDeAportes.PeriodoDePrueba p, UUID periodoId, int numero, LocalDate limite, LocalDate gracia) {
        var cupos = p.cupos().stream()
                .map(c -> new CalendarioDelPeriodo.Cupo(c.cupoId(), c.participanteId(), bob("500.00")))
                .toList();
        return new CalendarioDelPeriodo.Periodo(periodoId, p.grupoId(), numero, "ABIERTO", limite, gracia, cupos);
    }

    /** Un grupo con el periodo 1 abierto y sus cuotas generadas (todas PENDIENTE), y el periodo 2 cargado en grupos. */
    record Grupo(FixturaDeAportes.PeriodoDePrueba p, UUID periodo2) {
        CalendarioDelPeriodo.Periodo dos() {
            return periodo(p, periodo2, 2, LIMITE_2, GRACIA_2);
        }
    }

    Grupo grupoConPeriodoUnoGenerado(int cupos) {
        fixtura.feriado(LocalDate.of(2026, 6, 6), "Dia del Maestro - sintetico de prueba");
        var p = fixtura.periodoAbierto(cupos, LIMITE_1, GRACIA_1);
        // El periodo 1 se genera ANTES de que venza (reloj en su fecha de inicio): nada que pasar a mora todavia.
        procesar(evento(periodo(p, p.periodoId(), 1, LIMITE_1, GRACIA_1)), el(LIMITE_1.minusDays(20)));
        UUID periodo2 = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO grupos.periodo (id, grupo_id, numero, fecha_inicio, fecha_limite_pago, fecha_fin_gracia, fecha_entrega_prevista, estado, monto_objetivo, cupos_morosos) VALUES (?, ?, 2, ?, ?, ?, ?, 'ABIERTO', ?, 0)
                """,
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
    List<UUID> cuotasDelUno(Grupo g) {
        List<UUID> ids = new ArrayList<>();
        for (var c : g.p().cupos()) {
            ids.add(dslFixtura
                    .fetchOne(
                            "SELECT id FROM aportes.obligacion_aporte WHERE periodo_id = ? AND cupo_id = ?",
                            g.p().periodoId(),
                            c.cupoId())
                    .get(0, UUID.class));
        }
        return ids;
    }

    /** Dato de prueba: la cuota ya pagada (como superusuario de la fixtura; el cobro tiene sus propias pruebas). */
    void pagada(UUID obligacionId) {
        dslFixtura.execute(
                "UPDATE aportes.obligacion_aporte SET monto_pagado = monto_esperado, estado = 'PAGADO' WHERE id = ?",
                obligacionId);
    }

    String estado(UUID obligacionId) {
        return dslFixtura
                .fetchOne("SELECT estado FROM aportes.obligacion_aporte WHERE id = ?", obligacionId)
                .get(0, String.class);
    }

    int avisosDeMora(UUID obligacionId) {
        return contar(
                "SELECT count(*)::int FROM aportes.evento_dominio WHERE tipo = 'aportes.cuota_en_mora' AND agregado_id = ?",
                obligacionId);
    }

    int avisosDeMoraDelGrupo(UUID grupoId) {
        return contar(
                """
                SELECT count(*)::int FROM aportes.evento_dominio WHERE tipo = 'aportes.cuota_en_mora' AND payload->>'grupoId' = ?
                """,
                grupoId.toString());
    }

    int rastros(UUID obligacionId) {
        return contar(
                """
                SELECT count(*)::int FROM comun.bitacora_evento WHERE entidad = 'obligacion_aporte' AND entidad_id = ? AND accion = 'CAMBIO_ESTADO' AND valor_nuevo->>'estado' = 'EN_MORA'
                """,
                obligacionId);
    }

    int cuotasDe(UUID periodoId) {
        return contar("SELECT count(*)::int FROM aportes.obligacion_aporte WHERE periodo_id = ?", periodoId);
    }
}
