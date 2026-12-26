package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.cumplimiento.dominio.PlazoDeCumplimiento;
import bo.aportaya.cumplimiento.dominio.PlazoDeCumplimiento.Situacion;
import bo.aportaya.cumplimiento.dominio.PlazoDeCumplimiento.Tipo;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-06 y R-UIF-25 · una persona registra que la revision se hizo. */
class CU06RevisionHechaTest extends EscenarioDeRevision {

    @Test
    @DisplayName(
            "Dado una revisión de conocimiento vencida · Cuando una persona de Cumplimiento registra que la hizo, con su resultado y su respaldo · Entonces sale de los plazos, la próxima fecha la calcula el sistema y queda quién y cuándo")
    void saleDeLosPlazos() {
        assertThat(de(Tipo.REVISION_CONOCIMIENTO, HOY))
                .extracting(PlazoDeCumplimiento::situacion)
                .containsExactly(Situacion.VENCIDO);

        var registrada = registrar();

        assertThat(registrada.esNueva()).isTrue();
        assertThat(registrada.proximaEl()).isEqualTo(LocalDate.of(2030, 12, 15));
        assertThat(de(Tipo.REVISION_CONOCIMIENTO, HOY)).isEmpty();
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM cumplimiento.revision_periodica_kyc
                         WHERE id = ? AND usuario_id = ? AND ejecutada_por = ? AND fecha_programada = '2030-06-10'
                           AND fecha_ejecutada = '2030-06-15' AND estado = 'EJECUTADA' AND resultado = 'RATIFICADA'
                           AND fundamento = ? AND respaldo = ?
                        """,
                        registrada.revisionId(),
                        persona,
                        analista.usuarioId(),
                        QUE_SE_MIRO,
                        DONDE))
                .isEqualTo(1);
        // La pantalla de plazos llega a la misma fecha por su cuenta.
        assertThat(de(Tipo.REVISION_CONOCIMIENTO, Instant.parse("2030-12-14T16:00:00Z")))
                .extracting(p -> p.venceEl().orElseThrow())
                .containsExactly(registrada.proximaEl());
    }

    @Test
    @DisplayName(
            "rechaza por R-UIF-25 una revision hecha sin persona, sin respaldo, con otro resultado, o de la propia persona")
    void sinFirma() {
        String revision =
                """
                INSERT INTO cumplimiento.revision_periodica_kyc
                    (usuario_id, fecha_programada, estado, ejecutada_por, resultado, fundamento, respaldo, fecha_ejecutada, registrada_en)
                VALUES ('%s', '2030-06-10', 'EJECUTADA', %s, %s, %s, %s, %s, '2030-06-15T16:00:00Z')
                """;
        String otra = "'" + analista.usuarioId() + "'";
        String fundamento = "'" + QUE_SE_MIRO + "'";
        for (Object[] c : new Object[][] {
            {"NULL", "'RATIFICADA'", fundamento, "'EXP-1'", "'2030-06-15'"},
            {"'" + persona + "'", "'RATIFICADA'", fundamento, "'EXP-1'", "'2030-06-15'"},
            {otra, "'ELEVADA'", fundamento, "'EXP-1'", "'2030-06-15'"},
            {otra, "'RATIFICADA'", "'corto'", "'EXP-1'", "'2030-06-15'"},
            {otra, "'RATIFICADA'", fundamento, "'  '", "'2030-06-15'"},
            {otra, "'RATIFICADA'", fundamento, "'EXP-1'", "'2030-06-01'"},
        }) {
            assertThat(rechazaLaBase(revision.formatted(persona, c[0], c[1], c[2], c[3], c[4])))
                    .contains("R-UIF-25");
        }
    }
}
