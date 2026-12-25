package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.cumplimiento.aplicacion.AnotarAvisoAlAfectado.Resultado;
import bo.aportaya.cumplimiento.dominio.ConteoDeAvisos.Situacion;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-55 · «notificado» es que a cada afectado le llego (condicion 137, R-SEG-21). */
class CU55AvisoALosAfectadosTest extends BaseDeAfectados {

    @Test
    @DisplayName("Dada una lista de afectados que cargó Seguridad · Cuando la misma persona la quiere confirmar ·"
            + " Entonces se rechaza y nadie recibe un aviso")
    void criterio5() {
        UUID incidente = incidente(true);
        UUID lista = cargar(incidente, personas(2));

        rechaza("AP-CU55-07", () -> resolver(incidente, lista, true, quienCarga));

        assertThat(eventos(incidente, "seguridad.titular_afectado")).isZero();
        assertThat(situacion(incidente)).isEqualTo(Situacion.POR_CONFIRMAR);
        assertThat(estado(incidente, quienCarga).porConfirmar().orElseThrow().laPuedeConfirmar())
                .isFalse();
        assertThat(estado(incidente, quienConfirma).porConfirmar().orElseThrow().laPuedeConfirmar())
                .isTrue();
        // La base tambien lo impide, aunque el servicio se equivoque.
        assertThat(rechazaLaBase(
                        "UPDATE cumplimiento.lista_afectados_incidente SET estado = 'CONFIRMADA', resuelta_por = cargada_por, resuelta_en = now() WHERE id = ?",
                        lista))
                .contains("ck_lista_afectados_segunda_persona");
    }

    @Test
    @DisplayName("Dada una lista confirmada por otra persona · Cuando a cada afectado le queda guardado su aviso ·"
            + " Entonces el incidente queda notificado con ese conteo")
    void criterio6() {
        UUID incidente = incidente(true);
        List<UUID> personas = personas(2);
        resolver(incidente, cargar(incidente, personas), true, quienConfirma);

        assertThat(eventos(incidente, "seguridad.titular_afectado")).isEqualTo(2);
        assertThat(situacion(incidente)).isEqualTo(Situacion.AVISANDO);

        assertThat(constancia(UUID.randomUUID(), incidente, personas.get(0))).isEqualTo(Resultado.ANOTADO);
        assertThat(incidentes.notificadoEn(incidente)).isEmpty();
        assertThat(constancia(UUID.randomUUID(), incidente, personas.get(1))).isEqualTo(Resultado.ANOTADO);

        assertThat(incidentes.notificadoEn(incidente)).isPresent();
        assertThat(situacion(incidente)).isEqualTo(Situacion.AVISADO);
        assertThat(eventos(incidente, "seguridad.titulares_notificados")).isEqualTo(1);
        assertThat(texto(
                        "SELECT payload->>'avisados' FROM cumplimiento.evento_dominio WHERE agregado_id = ? AND tipo = 'seguridad.titulares_notificados'",
                        incidente))
                .isEqualTo("2");
    }

    @Test
    @DisplayName("Dado un incidente sin avisos entregados · Cuando alguien lo quiere marcar como notificado ·"
            + " Entonces se rechaza")
    void criterio7() {
        UUID incidente = incidente(true);
        rechaza("AP-CU55-08", () -> cerrar(incidente));
        resolver(incidente, cargar(incidente, personas(1)), true, quienConfirma);
        rechaza("AP-CU55-08", () -> cerrar(incidente));
        hora = hora.plus(Duration.ofHours(25));
        rechaza("AP-CU55-08", () -> cerrar(incidente)); // a nadie le llego
        assertThat(situacion(incidente)).isEqualTo(Situacion.CON_FALLIDOS);

        assertThat(incidentes.notificadoEn(incidente)).isEmpty();
        assertThat(rechazaLaBase(
                        "UPDATE cumplimiento.incidente_seguridad SET notificado_a_titulares_en = now() WHERE id = ?",
                        incidente))
                .contains("R-SEG-21");
    }
}
