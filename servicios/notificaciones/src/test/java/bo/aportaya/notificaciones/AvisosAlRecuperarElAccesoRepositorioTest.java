package bo.aportaya.notificaciones;

import static bo.aportaya.notificaciones.dominio.AccesoDeLaCuenta.COMPLETO;
import static bo.aportaya.notificaciones.dominio.AccesoDeLaCuenta.NINGUNO;
import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.notificaciones.aplicacion.AvisosDelExpediente.Resultado;
import bo.aportaya.notificaciones.consumo.MovimientosDeEnsayo;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Al recuperar el acceso, {@code garantia} publica de nuevo: la persona recibe otro aviso y su constancia. */
class AvisosAlRecuperarElAccesoRepositorioTest extends BaseDeCuentaRestringida {

    @Test
    @DisplayName(
            "apelacion rechazada mientras estaba bloqueada: no deja constancia; al volver recibe un aviso con su constancia")
    void apelacionRechazadaMientrasEstabaBloqueada() {
        UUID persona = personaConTelefono();
        UUID expediente = UUID.randomUUID();
        restringir(persona, NINGUNO, MIERCOLES.minusSeconds(60));
        assertThat(apelacionRechazada(expediente, persona, "")).isEqualTo(Resultado.AVISADO_SIN_CONSTANCIA);
        assertThat(constancias(expediente)).isEmpty();

        hora = MIERCOLES.plus(Duration.ofDays(1));
        restringir(persona, COMPLETO, hora);
        String alVolver = ",\"motivoDelAviso\":\"ACCESO_RECUPERADO\",\"accesoDesde\":\"" + hora + "\"";
        assertThat(apelacionRechazada(expediente, persona, alVolver)).isEqualTo(Resultado.AVISADO);

        assertThat(bandeja(persona))
                .hasSize(2)
                .anySatisfy(a ->
                        assertThat(a.toString()).contains("Todavía no rige").doesNotContain("Quedó firme"))
                .anySatisfy(a -> assertThat(a.toString()).contains("Quedó firme"));
        assertThat(dslFixtura
                        .fetch(
                                """
                                SELECT (payload->>'tipo') || ' ' || (payload->>'guardadoEn')
                                  FROM notificaciones.evento_dominio
                                 WHERE tipo = 'notificaciones.aviso_guardado' AND agregado_id = ?
                                """,
                                expediente)
                        .getValues(0, String.class))
                .containsExactly("APELACION_RESUELTA 2026-11-12T19:00:00Z");
    }

    @Test
    @DisplayName("limite: el recordatorio que se repite al recuperar el acceso entra en la clave mas larga")
    void recordatorioAlVolver() {
        UUID persona = personaConTelefono();
        UUID expediente = UUID.randomUUID();
        String fecha = ",\"fechaLimite\":\"2026-11-20T03:59:59Z\"";
        assertThat(novedad("garantia.descargo_por_vencer", expediente, persona, fecha))
                .isEqualTo(Resultado.AVISADO);

        hora = MIERCOLES.plus(Duration.ofDays(1));
        restringir(persona, COMPLETO, hora);
        assertThat(novedad(
                        "garantia.descargo_por_vencer",
                        expediente,
                        persona,
                        fecha + ",\"motivoDelAviso\":\"ACCESO_RECUPERADO\",\"accesoDesde\":\"" + hora + "\""))
                .isEqualTo(Resultado.AVISADO);
        assertThat(bandeja(persona)).hasSize(2);
    }

    private Resultado apelacionRechazada(UUID expediente, UUID persona, String ademas) {
        return novedad("garantia.apelacion_resuelta", expediente, persona, ",\"aceptada\":\"false\"" + ademas);
    }

    private Resultado novedad(String tema, UUID expediente, UUID persona, String ademas) {
        var n = MovimientosDeEnsayo.leerExpediente(
                tema,
                UUID.randomUUID(),
                UUID.randomUUID(),
                MIERCOLES,
                "{\"expedienteId\":\"%s\",\"codigoExpediente\":\"EXP-1\",\"usuarioId\":\"%s\",\"tipo\":\"APORTE_IMPAGO\"%s}"
                        .formatted(expediente, persona, ademas));
        return comoServicio(() -> avisos.avisar(n, sistema()));
    }
}
