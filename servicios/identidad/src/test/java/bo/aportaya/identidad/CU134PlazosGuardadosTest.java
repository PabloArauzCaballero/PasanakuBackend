package bo.aportaya.identidad;

import static bo.aportaya.identidad.generado.Tables.EXPEDIENTE_MEDIDA_CUENTA;
import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.jooq.Field;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-134 · {@code docs/operacion/plazos-de-medida-corregir.sql}, tal cual se corre, contra PostgreSQL real. */
class CU134PlazosGuardadosTest extends EscenarioDeCU134 {

    /** Las 19:59:59 de La Paz: el cierre que guardaba el calculo anterior. */
    private static final OffsetDateTime ANTERIOR =
            OffsetDateTime.now(ZoneOffset.UTC).plusDays(3).with(LocalTime.of(23, 59, 59));

    @Test
    @DisplayName(
            "reintento de la correccion de plazos guardados: la primera corrida suma 4 horas a los abiertos y la segunda"
                    + " no cambia nada")
    void corrigeUnaSolaVez() throws IOException {
        UUID enDescargo = notificado();
        guardar(enDescargo, EXPEDIENTE_MEDIDA_CUENTA.FECHA_LIMITE_DESCARGO, ANTERIOR);
        UUID decidido = expedienteDecidido(persona(), persona(), persona());
        guardar(decidido, EXPEDIENTE_MEDIDA_CUENTA.FECHA_LIMITE_APELACION, ANTERIOR);
        UUID delCalculoNuevo = notificado();
        OffsetDateTime bueno = leer(delCalculoNuevo, EXPEDIENTE_MEDIDA_CUENTA.FECHA_LIMITE_DESCARGO);

        for (int corrida = 0; corrida < 2; corrida++) {
            corregir();
            assertThat(leer(enDescargo, EXPEDIENTE_MEDIDA_CUENTA.FECHA_LIMITE_DESCARGO))
                    .isAtSameInstantAs(ANTERIOR.plusHours(4));
            assertThat(leer(decidido, EXPEDIENTE_MEDIDA_CUENTA.FECHA_LIMITE_APELACION))
                    .isAtSameInstantAs(ANTERIOR.plusHours(4));
            assertThat(leer(delCalculoNuevo, EXPEDIENTE_MEDIDA_CUENTA.FECHA_LIMITE_DESCARGO))
                    .isAtSameInstantAs(bueno);
            assertThat(rastros(enDescargo)).isEqualTo(1);
            assertThat(rastros(decidido)).isEqualTo(1);
            assertThat(rastros(delCalculoNuevo)).isZero();
        }
    }

    @Test
    @DisplayName("rechaza reabrir un plazo ya vencido o de quien ya apelo: la correccion no lo toca")
    void noReabre() throws IOException {
        UUID vencido = notificado();
        guardar(vencido, EXPEDIENTE_MEDIDA_CUENTA.FECHA_LIMITE_DESCARGO, ANTERIOR.minusDays(8));
        UUID participante = persona();
        UUID apelado = expedienteDecidido(persona(), persona(), participante);
        guardar(apelado, EXPEDIENTE_MEDIDA_CUENTA.FECHA_LIMITE_APELACION, ANTERIOR);
        transaccion.execute(e -> medidas.apelar(
                apelado, "No fui yo: adjunto la denuncia policial del robo del telefono.", como(participante)));

        corregir();

        assertThat(leer(vencido, EXPEDIENTE_MEDIDA_CUENTA.FECHA_LIMITE_DESCARGO))
                .isAtSameInstantAs(ANTERIOR.minusDays(8));
        assertThat(leer(apelado, EXPEDIENTE_MEDIDA_CUENTA.FECHA_LIMITE_APELACION))
                .isAtSameInstantAs(ANTERIOR);
        assertThat(rastros(vencido) + rastros(apelado)).isZero();
    }

    private static UUID notificado() {
        UUID analista = persona();
        UUID id = proponer(analista, persona(), "FRAUDE_CON_EVIDENCIA", "SUSPENSION_TEMPORAL", false)
                .expediente()
                .id();
        transaccion.execute(e -> medidas.notificar(id, OffsetDateTime.now(), como(analista)));
        return id;
    }

    private static void corregir() throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        while (!Files.isDirectory(raiz.resolve("docs/operacion"))) {
            raiz = raiz.getParent();
        }
        String guion = Files.readString(raiz.resolve("docs/operacion/plazos-de-medida-corregir.sql"));
        dsl.connection(c -> {
            try (var s = c.createStatement()) {
                s.execute(guion);
            }
        });
    }

    private static void guardar(UUID id, Field<OffsetDateTime> columna, OffsetDateTime limite) {
        dsl.update(EXPEDIENTE_MEDIDA_CUENTA)
                .set(columna, limite)
                .where(EXPEDIENTE_MEDIDA_CUENTA.ID.eq(id))
                .execute();
    }

    private static OffsetDateTime leer(UUID id, Field<OffsetDateTime> columna) {
        return dsl.select(columna)
                .from(EXPEDIENTE_MEDIDA_CUENTA)
                .where(EXPEDIENTE_MEDIDA_CUENTA.ID.eq(id))
                .fetchSingle(columna);
    }

    private static int rastros(UUID id) {
        return dsl.fetchSingle(
                        "SELECT count(*)::int FROM comun.bitacora_evento WHERE entidad_id = ? AND origen = 'MIGRACION'",
                        id)
                .get(0, Integer.class);
    }
}
