package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.RegistrarAvisoGuardado.AvisoQueNoCorresponde;
import bo.aportaya.garantia.aplicacion.RegistrarAvisoGuardado.Resultado;
import bo.aportaya.garantia.dominio.AvisoGuardado;
import bo.aportaya.garantia.dominio.AvisoGuardado.Tipo;
import bo.aportaya.garantia.dominio.Firmeza.Situacion;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R-GAR-21 · una fecha imposible no abre ningun plazo, ni desde el servicio ni escribiendo directo en la base. */
class CU25FechaDelAvisoTest extends BaseDeExpediente {

    private void rechaza(Caso c, Tipo tipo, OffsetDateTime guardadoEn) {
        assertThatThrownBy(() -> registrar(aviso(c, tipo, guardadoEn)))
                .isInstanceOf(AvisoQueNoCorresponde.class)
                .hasMessageContaining("imposible");
    }

    private String laBase(Caso c, String tipo, String guardadoEn) {
        return rechazaLaBase(
                """
                INSERT INTO garantia.constancia_aviso_expediente (registro_id, tipo, origen, guardado_en, limite, evento_id)
                VALUES (?, ?, 'AVISO', %s, now() + interval '9 days', gen_random_uuid())
                """
                        .formatted(guardadoEn),
                c.expedienteId(),
                tipo);
    }

    @Test
    @DisplayName(
            "Dado un aviso con fecha anterior a la apertura, anterior al rechazo del descargo o futura · Cuando llega su constancia · Entonces se rechaza, no abre ningun plazo y la constancia verdadera sigue pudiendo entrar")
    void fechaImposible() {
        Caso c = sinAviso();
        for (var mala : List.of(
                ahora().minusYears(6), ahora().minusMinutes(5), ahora().plusMinutes(5), ahora().plusYears(70))) {
            rechaza(c, Tipo.DESCARGO_HABILITADO, mala);
        }
        assertThat(laBase(c, "DESCARGO_HABILITADO", "now() - interval '1 month'"))
                .contains("R-GAR-21");
        assertThat(laBase(c, "DESCARGO_HABILITADO", "now() + interval '1 hour'"))
                .contains("R-GAR-21");
        assertThat(laBase(c, "DESCARGO_RESUELTO", "now()"))
                .as("nadie rechazo nada")
                .contains("R-GAR-21");
        assertThat(situacion(c, Duration.ofDays(365))).isEqualTo(Situacion.EN_PLAZO_DE_DESCARGO);

        // El mensaje malo no ocupo el lugar del verdadero. Un segundo de diferencia entre relojes si se admite.
        assertThat(registrar(aviso(c, Tipo.DESCARGO_HABILITADO, ahora().plusSeconds(1))))
                .isEqualTo(Resultado.REGISTRADO);

        rechazarElDescargo(c);
        rechaza(c, Tipo.DESCARGO_RESUELTO, ahora().minusMinutes(5));
        assertThat(laBase(c, "DESCARGO_RESUELTO", "now() - interval '5 minutes'"))
                .contains("R-GAR-21");
        assertThat(registrar(aviso(c, Tipo.DESCARGO_RESUELTO, ahora()))).isEqualTo(Resultado.REGISTRADO);
    }

    @Test
    @DisplayName(
            "Dado un aviso que muestra una fecha limite absurda · Cuando llega su constancia · Entonces se rechaza y el plazo no corre")
    void fechaMostradaAbsurda() {
        Caso c = sinAviso();
        assertThatThrownBy(() -> registrar(new AvisoGuardado(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        Tipo.DESCARGO_HABILITADO,
                        c.expedienteId(),
                        c.usuario(),
                        ahora(),
                        Optional.of(ahora().plusYears(70)))))
                .isInstanceOf(AvisoQueNoCorresponde.class);
        assertThat(contar(
                        "SELECT count(*)::int FROM garantia.constancia_aviso_expediente WHERE registro_id = ?",
                        c.expedienteId()))
                .isZero();
    }
}
