package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.aportes.aplicacion.CU21AbrirCuotaDelPeriodo.Resultado;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * P-16 · «se puede abrir el periodo N con cuotas del N-1 impagas; la cuota impaga pasa a EN_MORA y sigue el debido
 * proceso». Nivel correcto del contrato: todos al dia; una impaga; todas impagas; parcial. Y el grupo {@code CONFORMADO}
 * sin turnos: lo que hace {@code aportes} (no ve el estado del grupo).
 */
class CU21P16PeriodoConImpagasTest extends BaseDeMoraAlAbrir {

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
    @DisplayName(
            "Dado un grupo con una cuota del periodo 1 vencida e impaga · Cuando se abre el periodo 2 · Entonces la "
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

        var aviso = dslFixtura.fetchOne(
                """
                SELECT payload->>'participanteId', payload->>'periodoId', payload->>'periodoAbiertoId', payload->>'montoPendiente', payload->>'moneda', (payload->>'diasMora')::int, payload->>'origenDeteccion' FROM aportes.evento_dominio WHERE tipo = 'aportes.cuota_en_mora' AND agregado_id = ?
                """,
                impaga);
        LocalDate finDeGracia = dslFixtura
                .fetchOne("SELECT fecha_fin_gracia FROM aportes.obligacion_aporte WHERE id = ?", impaga)
                .get(0, LocalDate.class);
        assertThat(aviso.get(0, String.class))
                .isEqualTo(g.p().cupos().get(2).participanteId().toString());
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
    @DisplayName(
            "Dado una cuota del periodo 1 pagada en parte y vencida · Cuando se abre el periodo 2 · Entonces pasa a "
                    + "EN_MORA sin tocar ningun importe y el aviso lleva lo que falta")
    void parcialPasaAMoraSinTocarImportes() {
        var g = grupoConPeriodoUnoGenerado(1);
        UUID cuota = cuotasDelUno(g).get(0);
        dslFixtura.execute(
                "UPDATE aportes.obligacion_aporte SET monto_pagado = 200.00, estado = 'PAGADO_PARCIAL' WHERE id = ?",
                cuota);

        procesar(evento(g.dos()));

        assertThat(estado(cuota)).isEqualTo("EN_MORA");
        var importes = dslFixtura.fetchOne(
                """
                SELECT monto_esperado::text, monto_pagado::text, monto_recargo::text, saldo_pendiente::text FROM aportes.obligacion_aporte WHERE id = ?
                """,
                cuota);
        assertThat(importes.get(0, String.class)).isEqualTo("500.00");
        assertThat(importes.get(1, String.class)).isEqualTo("200.00");
        assertThat(importes.get(2, String.class)).isEqualTo("0.00");
        assertThat(importes.get(3, String.class)).isEqualTo("300.00");
        assertThat(dslFixtura
                        .fetchOne(
                                """
                SELECT payload->>'montoPendiente' FROM aportes.evento_dominio WHERE tipo = 'aportes.cuota_en_mora' AND agregado_id = ?
                """,
                                cuota)
                        .get(0, String.class))
                .isEqualTo("300.00");
    }

    @Test
    @DisplayName("Dado un grupo CONFORMADO (sin turnos sorteados) cuyo periodo 2 llega abierto · Cuando aportes lo "
            + "procesa · Entonces genera las cuotas y pasa a mora igual: aportes no ve el estado del grupo; frenarlo es "
            + "de grupos (anotado en el REPORTE)")
    void grupoConformadoSinTurnos() {
        var g = grupoConPeriodoUnoGenerado(2);
        dslFixtura.execute("UPDATE grupos.grupo SET estado = 'CONFORMADO' WHERE id = ?", g.p().grupoId());

        var salida = procesar(evento(g.dos()));

        assertThat(salida.resultado()).isEqualTo(Resultado.GENERADA);
        assertThat(salida.creadas()).isEqualTo(2);
        assertThat(salida.enMora()).isEqualTo(2);
    }
}
