package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Con una cuota vencida nadie sale del grupo sin pagarla. {@code aportes} es un doble de contrato (cuanto hay vencido). */
class CU65RetiroConCuotaVencidaTest extends BaseDeCicloCompleto {

    @Test
    @DisplayName(
            "Dado quien tiene una cuota vencida, aunque esté en su plazo de gracia · Cuando pide retirarse · Entonces se rechaza con el importe que debe, sigue en el grupo con su cupo y, al pagarla, puede irse")
    void primeroPaga() {
        UUID grupo = iniciado();
        Turno ultimo = turnos(grupo).get(2);
        confirmarCuotas(ultimo, java.time.OffsetDateTime.now().minusMinutes(1));

        var rechazo = catchThrowableOfType(ErrorDeNegocio.class, () -> pedirRetiroDebiendo(ultimo, "100.00", "100.00"));

        assertThat(rechazo.codigo().toString()).isEqualTo("AP-CU65-06");
        assertThat(rechazo.detalle()).containsEntry("monto", "100.00").containsEntry("moneda", "BOB");
        assertThat(situacion(ultimo)).isEqualTo("ACTIVO/1/0");

        pedirRetiroDebiendo(ultimo, "200.00", "0.00");
        assertThat(situacion(ultimo)).isEqualTo("RETIRADO/0/1");
    }

    @Test
    @DisplayName("rechaza: quien ya cobró y debe una cuota vencida recibe AP-CU65-02, con todo lo que le falta aportar")
    void quienYaCobro() {
        UUID grupo = iniciado();
        List<Turno> turnos = turnos(grupo);
        entregar(grupo, turnos.get(0), UUID.randomUUID());
        confirmarCuotas(turnos.get(0), java.time.OffsetDateTime.now().minusMinutes(1));

        var rechazo = catchThrowableOfType(
                ErrorDeNegocio.class, () -> pedirRetiroDebiendo(turnos.get(0), "100.00", "100.00"));

        assertThat(rechazo.codigo().toString()).isEqualTo("AP-CU65-02");
        assertThat(situacion(turnos.get(0))).isEqualTo("ACTIVO/1/0");
    }

    /** estado / cupos que tiene / solicitudes de retiro. */
    private static String situacion(Turno t) {
        return uno(
                """
                SELECT p.estado || '/' || (SELECT count(*) FROM grupos.cupo c WHERE c.participante_id = p.id)
                       || '/' || (SELECT count(*) FROM grupos.solicitud_retiro s WHERE s.participante_id = p.id)
                  FROM grupos.participante p WHERE p.id = ?
                """,
                t.participanteId());
    }
}
