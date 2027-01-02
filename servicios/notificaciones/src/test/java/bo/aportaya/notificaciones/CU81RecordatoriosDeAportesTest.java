package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.notificaciones.aplicacion.RecordatoriosDeAportes.Estado;
import bo.aportaya.notificaciones.aplicacion.RecordatoriosDeAportes.Resumen;
import bo.aportaya.notificaciones.dominio.puertos.AportesParaAvisos.Obligacion;
import bo.aportaya.notificaciones.dominio.puertos.GruposParaAvisos.Grupo;
import bo.aportaya.notificaciones.dominio.puertos.GruposParaAvisos.Integrante;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H1.S4.M3 (D-16) · el trabajo {@code RecordatoriosDeAportes} contra los DOBLES de aportes y grupos, con PostgreSQL
 * real, catálogo real y rol {@code svc_notificaciones}. La escalera ({@code programacion_recordatorio}) es SINTÉTICA de
 * la prueba: no hay una sembrada (decisión de operaciones). Correcto, límite e inválido.
 */
class CU81RecordatoriosDeAportesTest extends BaseDeAvisosConsultados {

    private static final LocalDate HOY = LocalDate.parse("2026-12-10");

    private void escalera() {
        escalon("APORTE_POR_VENCER", -3);
        escalon("APORTE_POR_VENCER", 0);
        escalon("APORTE_VENCIDO", 2);
    }

    private void escalon(String tipo, int desfase) {
        dslFixtura.execute(
                """
                INSERT INTO notificaciones.programacion_recordatorio
                    (id, grupo_id, evento_id, desfase_dias, hora_envio, max_repeticiones, condicion, activa)
                VALUES (gen_random_uuid(), NULL,
                        (SELECT id FROM notificaciones.evento_notificable WHERE tipo = ?), ?, TIME '09:00', 1, 'SIEMPRE', true)
                """,
                tipo,
                (short) desfase);
    }

    private record Titular(UUID grupo, UUID participante, UUID usuario) {}

    private Titular titular() {
        var t = new Titular(UUID.randomUUID(), UUID.randomUUID(), fixtura.usuario());
        grupos.grupos.put(
                t.grupo(),
                new Grupo(
                        t.grupo(),
                        "Pasanaku sintetico",
                        2,
                        null,
                        List.of(new Integrante(t.participante(), t.usuario(), null, null))));
        return t;
    }

    private UUID obligacion(Titular t, LocalDate vence) {
        UUID id = UUID.randomUUID();
        aportes.obligaciones.add(
                new Obligacion(id, t.grupo(), t.participante(), new BigDecimal("500.00"), "BOB", vence));
        return id;
    }

    private Resumen correr() {
        return comoRolReal(() -> recordatorios.ejecutar(HOY.atTime(10, 15), sistema()));
    }

    @Test
    @DisplayName(
            "Dado una escalera de recordatorios de menos tres, cero y más dos días y obligaciones que vencen en tres días, hoy, hace dos días y mañana · Cuando el trabajo corre dos veces el mismo día · Entonces salen APORTE_POR_VENCER, APORTE_POR_VENCER y APORTE_VENCIDO una sola vez y nada para mañana")
    void correcto() {
        escalera();
        var t = titular();
        UUID en3 = obligacion(t, HOY.plusDays(3));
        UUID hoy = obligacion(t, HOY);
        UUID vencida = obligacion(t, HOY.minusDays(2));
        UUID manana = obligacion(t, HOY.plusDays(1));

        Resumen primera = correr();
        assertThat(primera.estado()).isEqualTo(Estado.COMPLETO);
        assertThat(primera.conAviso()).isEqualTo(3);
        assertThat(inApp("APORTE_POR_VENCER:" + en3 + ":PREVIO:-3:IN_APP"))
                .isEqualTo(
                        "El aporte de 500.00 BOB al grupo Pasanaku sintetico vence el 13/12/2026. Podés pagarlo desde la app.");
        assertThat(inApp("APORTE_POR_VENCER:" + hoy + ":VENCIMIENTO:0:IN_APP")).isNotNull();
        assertThat(inApp("APORTE_VENCIDO:" + vencida + ":GRACIA:2:IN_APP"))
                .isEqualTo(
                        "El aporte de 500.00 BOB al grupo Pasanaku sintetico venció el 08/12/2026. Regularizalo para evitar mora.");
        assertThat(enviosConPrefijo("APORTE_POR_VENCER:" + manana)).isZero();
        // La ventana pedida a aportes sale de la escalera: [hoy - 2, hoy + 3].
        assertThat(aportes.pedidos.get(0)).containsExactly(HOY.minusDays(2), HOY.plusDays(3));

        int envios = enviosConPrefijo("APORTE_");
        assertThat(envios).isEqualTo(3);
        correr();
        assertThat(enviosConPrefijo("APORTE_")).isEqualTo(envios);
    }

    @Test
    @DisplayName(
            "Dado que no hay escalera de recordatorios activa · Cuando corre el trabajo · Entonces no se le pregunta nada a aportes y no sale ningún aviso")
    void sinEscalera() {
        var t = titular();
        obligacion(t, HOY);
        assertThat(correr().estado()).isEqualTo(Estado.SIN_ESCALERA);
        assertThat(aportes.pedidos).isEmpty();
        assertThat(enviosConPrefijo("APORTE_")).isZero();
    }

    @Test
    @DisplayName(
            "Dado ciento treinta obligaciones abiertas que hoy no tocan ningún escalón · Cuando corre el trabajo · Entonces se revisan todas en páginas de sesenta y no sale ningún aviso")
    void paginacion() {
        escalera();
        var t = titular();
        for (int i = 0; i < 130; i++) {
            obligacion(t, HOY.plusDays(1));
        }
        Resumen r = correr();
        assertThat(r.revisadas()).isEqualTo(130);
        assertThat(r.conAviso()).isZero();
        assertThat(aportes.pedidos).hasSize(3);
        assertThat(enviosConPrefijo("APORTE_")).isZero();
    }

    @Test
    @DisplayName(
            "rechaza dueños que fallan: aportes caido corta la vuelta sin avisar; grupos caido deja sus obligaciones para la proxima; titular que grupos no da no se avisa")
    void invalido() {
        escalera();
        var t = titular();
        UUID venceHoy = obligacion(t, HOY);

        aportes.caido = true;
        assertThat(correr().estado()).isEqualTo(Estado.CORTADO);
        assertThat(enviosConPrefijo("APORTE_POR_VENCER:" + venceHoy)).isZero();

        aportes.caido = false;
        grupos.caido = true;
        Resumen conGruposCaido = correr();
        assertThat(conGruposCaido.estado()).isEqualTo(Estado.COMPLETO);
        assertThat(conGruposCaido.conGruposCaido()).isEqualTo(1);
        assertThat(enviosConPrefijo("APORTE_POR_VENCER:" + venceHoy)).isZero();

        grupos.caido = false;
        var huerfana = new Titular(t.grupo(), UUID.randomUUID(), null);
        UUID sinTitular = obligacion(huerfana, HOY);
        Resumen r = correr();
        assertThat(r.sinTitular()).isEqualTo(1);
        assertThat(enviosConPrefijo("APORTE_POR_VENCER:" + venceHoy)).isEqualTo(1);
        assertThat(enviosConPrefijo("APORTE_POR_VENCER:" + sinTitular)).isZero();
    }
}
