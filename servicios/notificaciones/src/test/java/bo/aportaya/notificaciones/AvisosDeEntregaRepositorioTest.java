package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.notificaciones.aplicacion.AvisosDeMovimientos.Resultado;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 62: quien espera su entrega sabe por que no le llega, y sabe cuando se pidio el pago. */
class AvisosDeEntregaRepositorioTest extends BaseDeMovimientos {

    private static final String EN_ESPERA = "entregas.entrega_en_espera";
    private static final String ORDENADO = "entregas.desembolso_ordenado";

    private static String cuerpo(UUID periodo, UUID persona) {
        return "{\"periodoId\":\"%s\",\"usuarioId\":\"%s\",\"monto\":\"6000.00\",\"cuentaEnmascarada\":\"****5678\"}"
                .formatted(periodo, persona);
    }

    @Test
    @DisplayName("primero «en espera», despues «se pidio el envio», uno de cada uno y sin importe ni cuenta")
    void losDos() {
        proveedorDePush();
        UUID persona = personaConTelefono();
        UUID periodo = UUID.randomUUID();
        String cuerpo = cuerpo(periodo, persona);

        llega(EN_ESPERA, UUID.randomUUID(), periodo, DE_NOCHE, cuerpo);
        assertThat(llega(ORDENADO, UUID.randomUUID(), UUID.randomUUID(), DE_NOCHE, cuerpo))
                .isEqualTo(Resultado.AVISADO);
        // La orden rechazada y pedida de nuevo es otra orden del MISMO periodo.
        llega(ORDENADO, UUID.randomUUID(), UUID.randomUUID(), DE_NOCHE, cuerpo);

        assertThat(bandeja(persona))
                .hasSize(2)
                .anySatisfy(a -> assertThat(a)
                        .startsWith("Tu entrega está en espera |")
                        .contains("falta completar los aportes del grupo"))
                .anySatisfy(a -> assertThat(a).startsWith("Ya se pidió el envío de tu entrega |"))
                .allSatisfy(a -> assertThat(a).doesNotContain("6000", "5678"));
        assertThat(enviosPorPush(persona)).as(estados(persona)).isEqualTo(2);
    }

    @Test
    @DisplayName("si «se pidio el pago» llega antes, «en espera» ya no sale")
    void enOtroOrden() {
        UUID persona = fixtura.usuario();
        UUID periodo = UUID.randomUUID();

        llega(ORDENADO, UUID.randomUUID(), UUID.randomUUID(), DE_NOCHE, cuerpo(periodo, persona));

        assertThat(llega(EN_ESPERA, UUID.randomUUID(), periodo, DE_NOCHE, cuerpo(periodo, persona)))
                .isEqualTo(Resultado.SUPERADO);
        assertThat(bandeja(persona)).isEmpty();
    }

    @Test
    @DisplayName("quien nunca espero no recibe el segundo; un pedido anterior al pacto no avisa ni falla")
    void sinEsperaPrevia() {
        UUID persona = fixtura.usuario();

        assertThat(llega(ORDENADO, UUID.randomUUID(), UUID.randomUUID(), DE_NOCHE, cuerpo(UUID.randomUUID(), persona)))
                .isEqualTo(Resultado.SUPERADO);
        assertThat(llega(
                        ORDENADO,
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        DE_NOCHE,
                        "{\"entregaId\":\"" + UUID.randomUUID() + "\"}"))
                .isEqualTo(Resultado.SIN_DESTINATARIO);

        assertThat(bandeja(persona)).isEmpty();
    }
}
