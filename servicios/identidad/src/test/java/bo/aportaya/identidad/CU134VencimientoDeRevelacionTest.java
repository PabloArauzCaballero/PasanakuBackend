package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.identidad.aplicacion.AvisoDeAcceso;
import bo.aportaya.identidad.aplicacion.CU134ConsultarParticipante;
import bo.aportaya.identidad.infraestructura.MedidasDeCuentaRepositorio;
import bo.aportaya.identidad.infraestructura.ParticipantesRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** E13 H2.S2.M1 · un dato revelado vence a los 15 minutos (D-3, provisional), con el rol real y el reloj fijo. */
class CU134VencimientoDeRevelacionTest extends EscenarioDeCU134 {

    private static final Instant AHORA = Instant.parse("2026-12-27T14:00:00Z");

    @Test
    @DisplayName("Dado un reloj fijo · Cuando se revela un dato · Entonces vence 15 minutos despues")
    void venceALosQuinceMinutos() {
        UUID operador = persona();
        UUID participante = persona();
        var consulta = new CU134ConsultarParticipante(
                new Datos(dsl),
                new ParticipantesRepositorio(),
                new MedidasDeCuentaRepositorio(),
                (actor, evidencia, acto, recurso) -> true,
                Reloj.fijo(AHORA),
                new AvisoDeAcceso(new Outbox("identidad"), new SimpleMeterRegistry()),
                120,
                30);

        var dato = transaccion.execute(estado -> {
            siembra.execute("SET LOCAL ROLE svc_identidad");
            return consulta.revelar(
                    participante, "TELEFONO", "Verificar titularidad de prueba", "x", "10.0.0.1", como(operador));
        });

        assertThat(dato).isPresent();
        assertThat(dato.orElseThrow().venceEn()).isEqualTo(OffsetDateTime.parse("2026-12-27T14:15:00Z"));
        assertThat(CU134ConsultarParticipante.VIGENCIA_DE_LA_REVELACION.toSeconds())
                .isEqualTo(900);
    }
}
