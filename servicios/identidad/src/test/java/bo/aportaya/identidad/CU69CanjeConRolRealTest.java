package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.identidad.aplicacion.ConsumirInvitacion;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * R2-05 · el canje de una invitacion con el ROL REAL del servicio ({@code svc_identidad}) SIEMPRE, no solo en el modo
 * barrido. La invitacion de OTRA persona no es visible para quien canjea (politica de fila de {@code token_verificacion});
 * antes, con el rol real, el intento se trataba como token inexistente y NO dejaba el rastro {@code CANAL_NO_COINCIDE}
 * que exige CU-69. Datos sinteticos.
 */
class CU69CanjeConRolRealTest extends BaseDeEmisionDeInvitacion {

    @Test
    @DisplayName("rls: con el rol real, el intento de canjear la invitacion de otra persona deja el rastro"
            + " CANAL_NO_COINCIDE y no consume nada")
    void canjeAjenoDejaRastro() {
        var token = emitir(UUID.randomUUID(), grupo, telefono);
        UUID ajeno = fixtura.usuario(
                "+591" + String.format("%08d", Math.abs(UUID.randomUUID().hashCode() % 100000000)));

        Optional<ConsumirInvitacion.Consumo> canje = canjearComoServicio(token, ajeno);

        assertThat(canje).isEmpty();
        assertThat(resultados(token)).containsExactly("CANAL_NO_COINCIDE");
        assertThat(estado(token)).isNotEqualTo("CONSUMIDO");
    }

    @Test
    @DisplayName("rls: con el rol real, el destinatario canjea su invitacion y queda el rastro VALIDO")
    void elDestinatarioCanjea() {
        var token = emitir(UUID.randomUUID(), grupo, telefono);

        Optional<ConsumirInvitacion.Consumo> canje = canjearComoServicio(token, destinatario);

        assertThat(canje).isPresent();
        assertThat(resultados(token)).containsExactly("VALIDO");
    }

    private Optional<ConsumirInvitacion.Consumo> canjearComoServicio(
            bo.aportaya.identidad.aplicacion.EmitirTokenDeInvitacion.Emitido token, UUID usuario) {
        AHORA.set(AHORA.get().plusSeconds(1));
        return tx.execute(s -> {
            dsl.execute("SET LOCAL ROLE svc_identidad");
            return consumir.ejecutar(token.tokenId(), grupo, UUID.randomUUID(), token.token(), ORIGEN, ctx(usuario));
        });
    }
}
