package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.notificaciones.aplicacion.AvisosDeMovimientos.Resultado;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 75 · a la persona se le dice que la restringieron por una deuda, que se la levantaron y que se le sumo un recargo. */
class AvisosDeRestriccionYRecargoRepositorioTest extends BaseDeMovimientos {

    private static final String RESTRINGIDO = "garantia.usuario_restringido";
    private static final String LEVANTADA = "garantia.restriccion_levantada";
    private static final String GENERADO = "aportes.recargo_generado";
    private static final String ANULADO = "aportes.recargo_anulado";
    private static final String REPUESTO = "aportes.recargo_repuesto";

    @Test
    @DisplayName("idempotencia: quitado, repuesto y quitado otra vez avisa cada vez, sin repetir ante un reintento")
    void quitarReponerQuitar() throws Exception {
        sembrarPlantillas();
        UUID persona = fixtura.usuario();
        UUID recargo = UUID.randomUUID();
        UUID otraVez = UUID.randomUUID();
        String primero = quitado(recargo, persona, false);

        llega(ANULADO, UUID.randomUUID(), recargo, DE_NOCHE, primero);
        llega(REPUESTO, UUID.randomUUID(), recargo, DE_NOCHE, primero);
        llega(ANULADO, otraVez, recargo, DE_NOCHE, quitado(recargo, persona, true));
        assertThat(llega(ANULADO, otraVez, recargo, DE_NOCHE, quitado(recargo, persona, true)))
                .isEqualTo(Resultado.YA_PROCESADO);

        assertThat(bandeja(persona))
                .hasSize(3)
                .filteredOn(a -> a.startsWith("Quitamos un recargo |"))
                .hasSize(2)
                .allSatisfy(
                        a -> assertThat(a).contains("cuenta estaba suspendida").doesNotContain("lo que nos contaste"));
    }

    @Test
    @DisplayName(
            "fuera de orden: si el segundo «lo quitamos» llega primero, ni el repuesto ni el primero salen después")
    void elUltimoLlegaPrimero() throws Exception {
        sembrarPlantillas();
        UUID persona = fixtura.usuario();
        UUID recargo = UUID.randomUUID();

        llega(ANULADO, UUID.randomUUID(), recargo, DE_NOCHE, quitado(recargo, persona, true));

        assertThat(llega(REPUESTO, UUID.randomUUID(), recargo, DE_NOCHE, quitado(recargo, persona, false)))
                .isEqualTo(Resultado.SUPERADO);
        assertThat(llega(ANULADO, UUID.randomUUID(), recargo, DE_NOCHE, quitado(recargo, persona, false)))
                .isEqualTo(Resultado.SUPERADO);
        assertThat(bandeja(persona)).hasSize(1);
    }

    private static String quitado(UUID recargo, UUID persona, boolean despuesDeReponer) {
        return "{\"obligacionId\":\"%s\",\"usuarioId\":\"%s\",\"monto\":\"10.00\",\"moneda\":\"BOB\",\"porSuspension\":\"true\",\"despuesDeReponer\":\"%s\"}"
                .formatted(recargo, persona, despuesDeReponer);
    }

    private void sembrarPlantillas() throws Exception {
        dslFixtura.execute(Files.readString(Path.of("")
                .toAbsolutePath()
                .resolve("../../sql/60_semillas/15-eventos-y-plantillas.sql")
                .normalize()));
    }

    @Test
    @DisplayName("limite: el recargo que vuelve avisa una vez, y un «lo quitamos» que llega después ya no sale")
    void recargoRepuesto() throws Exception {
        dslFixtura.execute(Files.readString(Path.of("")
                .toAbsolutePath()
                .resolve("../../sql/60_semillas/15-eventos-y-plantillas.sql")
                .normalize()));
        UUID persona = fixtura.usuario();
        UUID evento = UUID.randomUUID();
        UUID recargo = UUID.randomUUID();
        String cuerpo = "{\"obligacionId\":\"%s\",\"usuarioId\":\"%s\",\"monto\":\"10.00\",\"moneda\":\"BOB\"}"
                .formatted(recargo, persona);

        llega("aportes.recargo_repuesto", evento, recargo, DE_NOCHE, cuerpo);
        assertThat(llega("aportes.recargo_repuesto", evento, recargo, DE_NOCHE, cuerpo))
                .isEqualTo(Resultado.YA_PROCESADO);
        assertThat(llega("aportes.recargo_anulado", UUID.randomUUID(), recargo, DE_NOCHE, cuerpo))
                .isEqualTo(Resultado.SUPERADO);

        assertThat(bandeja(persona))
                .singleElement()
                .asString()
                .startsWith("Volvemos a sumar un recargo |")
                .contains("10.00 BOB", "vuelve a quedar por pagar");
    }

    @Test
    @DisplayName("restringida: se entera una vez, sabe que puede pagar igual, y otra cuando se la levantan")
    void restringidaYLevantada() {
        UUID persona = fixtura.usuario();
        UUID restriccion = UUID.randomUUID();

        assertThat(llegaResolucion(RESTRINGIDO, restriccion, restringida(restriccion, persona)))
                .isEqualTo(Resultado.AVISADO);
        llegaResolucion(RESTRINGIDO, restriccion, restringida(restriccion, persona));

        assertThat(bandeja(persona))
                .singleElement()
                .asString()
                .startsWith("Limitamos tu cuenta por una deuda |")
                .contains("Pagar no está limitado", "sin fecha de fin")
                .doesNotContain("sintetico", "800");

        llegaResolucion(LEVANTADA, restriccion, levantada(restriccion, persona));

        assertThat(bandeja(persona)).hasSize(2).anySatisfy(a -> assertThat(a)
                .startsWith("Levantamos la restricción por deuda |")
                .doesNotContain("sintetico"));
    }

    @Test
    @DisplayName("si el levantamiento llego antes, no se le dice que esta restringida")
    void levantadaPrimero() {
        UUID persona = fixtura.usuario();
        UUID restriccion = UUID.randomUUID();

        llegaResolucion(LEVANTADA, restriccion, levantada(restriccion, persona));

        assertThat(llegaResolucion(RESTRINGIDO, restriccion, restringida(restriccion, persona)))
                .isEqualTo(Resultado.SUPERADO);
        assertThat(bandeja(persona)).singleElement().asString().startsWith("Levantamos la restricción");
    }

    @Test
    @DisplayName("un recargo avisa una vez, con su importe en la app; sin persona no avisa a nadie")
    void recargo() {
        UUID persona = fixtura.usuario();
        UUID recargo = UUID.randomUUID();

        llega(GENERADO, UUID.randomUUID(), recargo, DE_NOCHE, cargo(recargo, persona.toString()));
        llega(GENERADO, UUID.randomUUID(), recargo, DE_NOCHE, cargo(recargo, persona.toString()));

        assertThat(bandeja(persona))
                .singleElement()
                .asString()
                .startsWith("Se sumó un recargo a tu cuota |")
                .contains("15.00 BOB");
        assertThat(llega(GENERADO, UUID.randomUUID(), UUID.randomUUID(), DE_NOCHE, cargo(recargo, "")))
                .isEqualTo(Resultado.SIN_DESTINATARIO);
    }

    @Test
    @DisplayName("el importe del recargo no esta en la plantilla del telefono, si en la app y en el correo")
    void importeSoloEnLaAppYElCorreo() {
        assertThat(dslFixtura
                        .fetch(
                                """
                                SELECT p.canal FROM notificaciones.version_plantilla v
                                  JOIN notificaciones.plantilla_mensaje p ON p.id = v.plantilla_id
                                 WHERE p.codigo LIKE 'MORA_APLICADA_%' AND v.version = 2 AND v.cuerpo LIKE '%{{monto}}%'
                                 ORDER BY 1
                                """)
                        .getValues(0, String.class))
                .containsExactly("CORREO", "IN_APP");
    }

    @Test
    @DisplayName("si el recargo ya se quito, el aviso de que se sumo no sale")
    void recargoYaQuitado() {
        UUID persona = fixtura.usuario();
        UUID recargo = UUID.randomUUID();

        llega(ANULADO, UUID.randomUUID(), recargo, DE_NOCHE, cargo(recargo, persona.toString()));

        assertThat(llega(GENERADO, UUID.randomUUID(), recargo, DE_NOCHE, cargo(recargo, persona.toString())))
                .isEqualTo(Resultado.SUPERADO);
        assertThat(bandeja(persona)).singleElement().asString().startsWith("Ya no debés el recargo");
    }

    private static String restringida(UUID restriccion, UUID persona) {
        return "{\"restriccionId\":\"%s\",\"usuarioId\":\"%s\",\"nivel\":\"VETADO\",\"motivo\":\"sintetico\",\"montoAdeudado\":\"800.00\",\"vigenteHasta\":\"INDEFINIDA\"}"
                .formatted(restriccion, persona);
    }

    private static String levantada(UUID restriccion, UUID persona) {
        return "{\"restriccionId\":\"%s\",\"usuarioId\":\"%s\",\"motivo\":\"sintetico\",\"levantadaPor\":\"SISTEMA\"}"
                .formatted(restriccion, persona);
    }

    private static String cargo(UUID recargo, String persona) {
        return "{\"obligacionId\":\"%s\",\"usuarioId\":\"%s\",\"monto\":\"15.00\",\"moneda\":\"BOB\",\"severidad\":\"MORA\"}"
                .formatted(recargo, persona);
    }
}
