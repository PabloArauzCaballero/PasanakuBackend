package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.UUID;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * tanda2-l3l5 H1.S1.M8 (F1.L3.M08, regla 91.1.2) · cada importe de {@code grupos} lleva su moneda, y lo garantiza la
 * BASE (PostgreSQL real): un disparador la completa desde {@code grupo.moneda} cuando el escritor la omite, el CHECK
 * de dominio rechaza una moneda fuera de BOB/USD y el CHECK obligatorio (NOT VALID) rechaza dejarla en NULL.
 *
 * <p>Correcto: periodo y turno nuevos nacen con la moneda de su grupo. Limite: una moneda explicita se respeta; un
 * grupo en USD da periodos en USD. Invalido: moneda 'EUR'; moneda puesta en NULL por un UPDATE.
 */
class MonedaDeLosImportesDeGruposRepositorioTest extends BaseDeCU60 {

    private String monedaDe(String tabla, UUID id) {
        String sql =
                switch (tabla) {
                    case "periodo" -> "SELECT moneda FROM grupos.periodo WHERE id = ?";
                    case "turno" -> "SELECT moneda FROM grupos.turno WHERE id = ?";
                    case "solicitud_retiro" -> "SELECT moneda FROM grupos.solicitud_retiro WHERE id = ?";
                    case "traspaso_cupo" -> "SELECT moneda FROM grupos.traspaso_cupo WHERE id = ?";
                    default -> throw new IllegalArgumentException(tabla);
                };
        return dslFixtura.fetchValue(sql, id) + "";
    }

    @Test
    @DisplayName("correcto · un periodo insertado SIN moneda nace con la del grupo")
    void periodoNaceConLaMonedaDelGrupo() {
        UUID grupo = fixtura.grupoConformado(4);
        UUID periodo = fixtura.periodo(grupo, 1, new BigDecimal("400.00"));

        assertThat(monedaDe("periodo", periodo))
                .isEqualTo(dslFixtura.fetchValue("SELECT moneda FROM grupos.grupo WHERE id = ?", grupo));
    }

    @Test
    @DisplayName("limite · un grupo en USD da periodos en USD (no se supone BOB) y una moneda explicita se respeta")
    void grupoEnUsd() {
        UUID grupo = fixtura.grupoConformado(4);
        dslFixtura.execute("UPDATE grupos.grupo SET moneda = 'USD' WHERE id = ?", grupo);
        UUID periodo = fixtura.periodo(grupo, 1, new BigDecimal("100.00"));
        assertThat(monedaDe("periodo", periodo)).isEqualTo("USD");

        UUID explicito = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO grupos.periodo (id, grupo_id, numero, fecha_inicio, fecha_limite_pago, fecha_fin_gracia,
                   fecha_entrega_prevista, estado, monto_objetivo, cupos_morosos, moneda)
                VALUES (?, ?, 2, CURRENT_DATE, CURRENT_DATE, CURRENT_DATE, CURRENT_DATE, 'ABIERTO', 1, 0, 'BOB')
                """,
                explicito,
                grupo);
        assertThat(monedaDe("periodo", explicito)).isEqualTo("BOB");
    }

    @Test
    @DisplayName("invalido · una moneda fuera de BOB/USD se rechaza en la base")
    void monedaFueraDeDominio() {
        UUID grupo = fixtura.grupoConformado(4);
        UUID periodo = fixtura.periodo(grupo, 1, new BigDecimal("400.00"));

        assertThatThrownBy(() -> dslFixtura.execute("UPDATE grupos.periodo SET moneda = 'EUR' WHERE id = ?", periodo))
                .hasMessageContaining("ck_periodo_moneda");
    }

    @Test
    @DisplayName("invalido · una fila nueva no puede quedar sin moneda: poner NULL se rechaza (CHECK obligatorio)")
    void sinMonedaSeRechaza() {
        UUID grupo = fixtura.grupoConformado(4);
        UUID periodo = fixtura.periodo(grupo, 1, new BigDecimal("400.00"));

        assertThatThrownBy(() -> dslFixtura.execute("UPDATE grupos.periodo SET moneda = NULL WHERE id = ?", periodo))
                .hasMessageContaining("ck_periodo_moneda_obligatoria");
        assertThat(dslFixtura.fetchCount(
                        DSL.table("grupos.periodo"), DSL.field("id").eq(periodo)))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "correcto · solicitud de retiro y traspaso de cupo nacen con la moneda del grupo del participante / cupo")
    void retiroYTraspaso() {
        UUID grupo = fixtura.grupoConformado(4);
        dslFixtura.execute("UPDATE grupos.grupo SET moneda = 'USD' WHERE id = ?", grupo);
        UUID participante = fixtura.participanteSuelto(grupo);
        UUID retiro = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO grupos.solicitud_retiro (id, participante_id, motivo, solicitado_en, estado, liquidacion_calculada)
                VALUES (?, ?, 'prueba', now(), 'PENDIENTE', 0)
                """,
                retiro,
                participante);
        assertThat(monedaDe("solicitud_retiro", retiro)).isEqualTo("USD");

        UUID cupo = fixtura.cuposOcupados(grupo, 1).get(0);
        UUID traspaso = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO grupos.traspaso_cupo (id, cupo_id, participante_origen_id, participante_destino_id, motivo,
                   deuda_transferida, fecha)
                VALUES (?, ?, ?, ?, 'RETIRO', 0, now())
                """,
                traspaso,
                cupo,
                participante,
                participante);
        assertThat(monedaDe("traspaso_cupo", traspaso)).isEqualTo("USD");
    }
}
