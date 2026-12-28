package bo.aportaya.identidad;

import static bo.aportaya.identidad.generado.Tables.EXPEDIENTE_MEDIDA_CUENTA;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.dominio.PlazosDeMedida;
import bo.aportaya.identidad.infraestructura.FeriadosDeMedidas;
import bo.aportaya.plataforma.dominio.Reloj;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.jooq.Field;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-134 · {@code docs/operacion/plazos-de-medida-recalcular.sql}, tal cual se corre, contra PostgreSQL real. */
class CU134PlazosGuardadosTest extends EscenarioDeCU134 {

    private static final Field<OffsetDateTime> DESCARGO = EXPEDIENTE_MEDIDA_CUENTA.FECHA_LIMITE_DESCARGO;
    private static final Field<OffsetDateTime> APELACION = EXPEDIENTE_MEDIDA_CUENTA.FECHA_LIMITE_APELACION;
    private static final PlazosDeMedida.Politica CINCO_DIAS = new PlazosDeMedida.Politica(5, 5, 12, 90);

    @Test
    @DisplayName("reintento del recalculo de plazos: la primera corrida corrige los cortos y la segunda no cambia nada")
    void corrigeUnaSolaVez() throws IOException {
        UUID enDescargo = avisado();
        OffsetDateTime bueno = leer(enDescargo, DESCARGO);
        guardar(enDescargo, DESCARGO, bueno.minusDays(2).minusHours(4));
        UUID decidido = expedienteDecidido(persona(), persona(), persona());
        OffsetDateTime paraApelar = leer(decidido, APELACION);
        guardar(decidido, APELACION, paraApelar.minusHours(4));
        UUID masLargo = avisado();
        guardar(masLargo, DESCARGO, bueno.plusDays(3));

        for (int corrida = 0; corrida < 2; corrida++) {
            recalcular();
            assertThat(leer(enDescargo, DESCARGO)).isAtSameInstantAs(bueno);
            assertThat(leer(decidido, APELACION)).isAtSameInstantAs(paraApelar);
            assertThat(leer(masLargo, DESCARGO)).as("nunca acorta").isAtSameInstantAs(bueno.plusDays(3));
            assertThat(rastros(enDescargo)).isEqualTo(1);
            assertThat(rastros(decidido)).isEqualTo(1);
            assertThat(rastros(masLargo)).isZero();
        }
    }

    @Test
    @DisplayName("cuadre · el recalculo y la aplicacion dan la misma fecha, se avise el dia y a la hora que se avise")
    void igualQueLaAplicacion() throws IOException {
        List<UUID> casos = new ArrayList<>();
        List<OffsetDateTime> avisos = new ArrayList<>();
        ZonedDateTime desde = ZonedDateTime.now(Reloj.ZONA)
                .withMonth(12)
                .withDayOfMonth(20)
                .minusYears(1)
                .with(LocalTime.of(22, 0));
        for (int dia = 0; dia < 14; dia++) {
            UUID id = avisado();
            OffsetDateTime aviso = desde.plusDays(dia).toOffsetDateTime();
            guardar(id, EXPEDIENTE_MEDIDA_CUENTA.NOTIFICADA_EN, aviso);
            guardar(id, DESCARGO, aviso);
            casos.add(id);
            avisos.add(aviso);
        }
        recalcular();
        for (int i = 0; i < casos.size(); i++) {
            var aviso = avisos.get(i);
            var calendario = FeriadosDeMedidas.desde(
                    dsl, aviso.atZoneSameInstant(Reloj.ZONA).toLocalDate());
            assertThat(leer(casos.get(i), DESCARGO))
                    .as("avisada el " + aviso)
                    .isAtSameInstantAs(PlazosDeMedida.limiteDescargo(aviso, CINCO_DIAS, calendario));
        }
    }

    @Test
    @DisplayName("rechaza tocar a quien ya apelo o lo ya decidido, y sin los feriados de un anio no cambia nada")
    void loQueNoToca() throws IOException {
        UUID participante = persona();
        UUID apelado = expedienteDecidido(persona(), persona(), participante);
        OffsetDateTime corto = leer(apelado, APELACION).minusDays(3);
        guardar(apelado, APELACION, corto);
        OffsetDateTime descargoCorto = leer(apelado, DESCARGO).minusDays(3);
        guardar(apelado, DESCARGO, descargoCorto);
        transaccion.execute(e -> medidas.apelar(
                apelado, "No fui yo: adjunto la denuncia policial del robo del telefono.", como(participante)));
        recalcular();
        assertThat(leer(apelado, APELACION)).isAtSameInstantAs(corto);
        assertThat(leer(apelado, DESCARGO)).isAtSameInstantAs(descargoCorto);
        assertThat(rastros(apelado)).isZero();

        UUID lejos = avisado();
        OffsetDateTime sinFeriados = OffsetDateTime.now().plusYears(6);
        guardar(lejos, EXPEDIENTE_MEDIDA_CUENTA.NOTIFICADA_EN, sinFeriados);
        UUID cercano = avisado();
        OffsetDateTime antes = leer(cercano, DESCARGO).minusDays(2);
        guardar(cercano, DESCARGO, antes);
        try {
            assertThatThrownBy(CU134PlazosGuardadosTest::recalcular)
                    .hasStackTraceContaining("Faltan cargar los feriados");
            assertThat(leer(cercano, DESCARGO)).as("todo o nada").isAtSameInstantAs(antes);
        } finally {
            guardar(lejos, EXPEDIENTE_MEDIDA_CUENTA.NOTIFICADA_EN, OffsetDateTime.now());
        }
    }

    private static UUID avisado() {
        UUID analista = persona();
        UUID id = proponer(analista, persona(), "FRAUDE_CON_EVIDENCIA", "SUSPENSION_TEMPORAL", false)
                .expediente()
                .id();
        avisar(id, analista);
        return id;
    }

    private static void recalcular() throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        while (!Files.isDirectory(raiz.resolve("docs/operacion"))) {
            raiz = raiz.getParent();
        }
        String guion = Files.readString(raiz.resolve("docs/operacion/plazos-de-medida-recalcular.sql"));
        dsl.connection(c -> {
            try (var s = c.createStatement()) {
                s.execute(guion);
            }
        });
    }

    private static void guardar(UUID id, Field<OffsetDateTime> columna, OffsetDateTime limite) {
        siembra.update(EXPEDIENTE_MEDIDA_CUENTA)
                .set(columna, limite)
                .where(EXPEDIENTE_MEDIDA_CUENTA.ID.eq(id))
                .execute();
    }

    private static OffsetDateTime leer(UUID id, Field<OffsetDateTime> columna) {
        return siembra.select(columna)
                .from(EXPEDIENTE_MEDIDA_CUENTA)
                .where(EXPEDIENTE_MEDIDA_CUENTA.ID.eq(id))
                .fetchSingle(columna);
    }

    private static int rastros(UUID id) {
        return siembra.fetchSingle(
                        "SELECT count(*)::int FROM comun.bitacora_evento WHERE entidad_id = ? AND origen = 'MIGRACION'",
                        id)
                .get(0, Integer.class);
    }
}
