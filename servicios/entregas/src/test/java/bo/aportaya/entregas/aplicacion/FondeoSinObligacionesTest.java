package bo.aportaya.entregas.aplicacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.entregas.dominio.puertos.RecaudoDelPozo;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * B1 (EJEC10) · CU-22 distingue «aportes respondio que el periodo no tiene obligaciones» (AP-CU22-12, reintentar no
 * sirve) de «aportes no respondio» (AP-CU22-06, reintentar si). Doble declarado del puerto {@link RecaudoDelPozo}; el
 * registro local no se alcanza en ninguno de los dos casos (no se escribe nada).
 */
class FondeoSinObligacionesTest {

    private static final bo.aportaya.entregas.dominio.puertos.TitularDelTurno CON_DUENO =
            turno -> java.util.Optional.of(
                    new bo.aportaya.entregas.dominio.puertos.TitularDelTurno.Respuesta(java.util.Optional.of(turno)));

    private static final ContextoSesion CTX = ContextoSesion.de(
            UUID.randomUUID(), "BACKOFFICE", new Traza(UUID.randomUUID().toString()));

    private static CU22EntregarPozoCompleto.Entrada entrada() {
        UUID x = UUID.randomUUID();
        return new CU22EntregarPozoCompleto.Entrada(
                x, x, x, x, x, "TRANSFERENCIA_BANCARIA", LocalDate.now(), "fondeo-b1");
    }

    private static String codigoAl(RecaudoDelPozo aportes) {
        var cu = new CU22EntregarPozoCompleto(aportes, null, CON_DUENO);
        try {
            cu.fondear(entrada(), CTX);
            return "sin error";
        } catch (ErrorDeNegocio e) {
            return e.codigo().valor();
        }
    }

    @Test
    @DisplayName("INVALIDO · periodo sin obligaciones: AP-CU22-12, no el «aportes no respondio» de AP-CU22-06")
    void sinObligaciones() {
        assertThat(codigoAl(periodo -> {
                    throw new RecaudoDelPozo.PeriodoSinObligaciones(periodo);
                }))
                .isEqualTo("AP-CU22-12");
    }

    @Test
    @DisplayName("INVALIDO · aportes caido sigue siendo AP-CU22-06 (reintentable)")
    void caidoSigueSiendo06() {
        assertThat(codigoAl(periodo -> Optional.empty())).isEqualTo("AP-CU22-06");
    }

    @Test
    @DisplayName("LIMITE · el mensaje de AP-CU22-12 no invita a reintentar: dice que primero van las obligaciones")
    void mensajeAccionable() {
        assertThatThrownBy(() -> new CU22EntregarPozoCompleto(
                                p -> {
                                    throw new RecaudoDelPozo.PeriodoSinObligaciones(p);
                                },
                                null,
                                CON_DUENO)
                        .fondear(entrada(), CTX))
                .hasMessageContaining("no tiene obligaciones")
                .hasMessageNotContaining("no respondi");
    }
}
