package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.notificaciones.aplicacion.AvisosDeMovimientos.Resultado;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 96: «tu grupo se completo» y «te acreditamos tu turno» salen con lo que trae el evento, sin preguntarle a nadie. */
class CU80GrupoYEntregaTest extends BaseDeMovimientos {

    private static final String INICIADO = "grupos.grupo_iniciado";
    private static final String ACREDITADO = "entregas.desembolso_acreditado";

    @Test
    @DisplayName(
            "Dado un grupo que arranca y una persona con dos cupos · Cuando llega grupos.grupo_iniciado · Entonces cada persona recibe un solo aviso GRUPO_COMPLETO con el nombre del grupo, los cupos y la fecha en que arranca")
    void grupoCompleto() {
        UUID conDos = fixtura.usuario();
        UUID otra = fixtura.usuario();
        UUID grupo = UUID.randomUUID();
        String cuerpo =
                "{\"grupoId\":\"%s\",\"grupoNombre\":\"Los Pinos\",\"cuposTotales\":3,\"periodo\":{\"fechaInicio\":\"2026-12-28\"},\"cupos\":[{\"usuarioId\":\"%s\"},{\"usuarioId\":\"%s\"},{\"usuarioId\":\"%s\"}]}"
                        .formatted(grupo, conDos, otra, conDos);

        llega(INICIADO, UUID.randomUUID(), grupo, DE_NOCHE, cuerpo);
        llega(INICIADO, UUID.randomUUID(), grupo, DE_NOCHE, cuerpo);

        assertThat(bandeja(conDos))
                .singleElement()
                .asString()
                .startsWith("El grupo se completó |")
                .contains("El grupo Los Pinos llenó sus 3 cupos y arranca el 28/12/2026");
        assertThat(bandeja(otra)).hasSize(1);
        String ilegible = cuerpo.replace("2026-12-28", "pronto");
        assertThatThrownBy(() -> llega(INICIADO, UUID.randomUUID(), UUID.randomUUID(), DE_NOCHE, ilegible))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName(
            "Dado un desembolso que el proveedor confirmó · Cuando llega entregas.desembolso_acreditado con quien cobró · Entonces esa persona recibe ENTREGA_ACREDITADA una sola vez, con el importe solo dentro de la app")
    void entregaAcreditada() {
        UUID persona = fixtura.usuario();
        UUID orden = UUID.randomUUID();
        String cuerpo =
                "{\"entregaId\":\"%s\",\"grupoId\":\"%s\",\"usuarioId\":\"%s\",\"monto\":\"6000.00\",\"moneda\":\"BOB\",\"referenciaProveedor\":\"r\"}"
                        .formatted(UUID.randomUUID(), UUID.randomUUID(), persona);

        llega(ACREDITADO, UUID.randomUUID(), orden, DE_NOCHE, cuerpo);
        llega(ACREDITADO, UUID.randomUUID(), orden, DE_NOCHE, cuerpo);

        assertThat(bandeja(persona))
                .singleElement()
                .asString()
                .startsWith("¡Te tocó la bolsa! |")
                .contains("6000.00 BOB", "Si no lo esperabas, escribinos por la app");
    }

    @Test
    @DisplayName(
            "Dado un evento anterior que no dice de quién es · Cuando notificaciones lo consume · Entonces no sale ningún aviso y el evento queda consumido")
    void eventoAnterior() {
        String grupo = "{\"cuposTotales\":3,\"cupos\":[{\"cupoId\":\"%s\"}]}".formatted(UUID.randomUUID());
        assertThat(llega(INICIADO, UUID.randomUUID(), UUID.randomUUID(), DE_NOCHE, grupo))
                .isEqualTo(Resultado.SIN_DESTINATARIO);
        String entrega = "{\"entregaId\":\"%s\",\"monto\":\"6000.00\",\"moneda\":\"BOB\"}".formatted(UUID.randomUUID());
        assertThat(llega(ACREDITADO, UUID.randomUUID(), UUID.randomUUID(), DE_NOCHE, entrega))
                .isEqualTo(Resultado.SIN_DESTINATARIO);
    }
}
