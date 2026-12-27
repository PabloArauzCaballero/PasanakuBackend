package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import bo.aportaya.identidad.dominio.OperacionAConfirmar;
import bo.aportaya.identidad.infraestructura.DesafioLocal;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.ResourceAccessException;

/** El segundo factor por correo, contra un doble del enviador: correcto, limite e invalido. */
class DesafioPorCorreoTest {

    private static final String DESTINO = "ana@example.com";
    private static final OperacionAConfirmar RETIRO = OperacionAConfirmar.de("RETIRO", null, null, null);

    private java.time.Instant hora = java.time.Instant.parse("2026-12-25T12:00:00Z");
    private final CorreoEnMemoria correo = new CorreoEnMemoria();
    private final DesafioLocal desafio = new DesafioLocal(correo, new CodigosEnMemoria(), new CupoLibre(), () -> hora);
    private final UUID usuario = UUID.randomUUID();

    @Test
    @DisplayName("correcto: el codigo sale una vez por correo de acceso y entra una sola vez")
    void codigoLlegaYValida() {
        desafio.emitir(usuario, "CORREO", DESTINO);

        assertThat(correo.enviados).hasSize(1);
        var enviado = correo.ultimo();
        assertThat(enviado.destino()).isEqualTo(DESTINO);
        assertThat(enviado.deAcceso()).isTrue();
        assertThat(enviado.codigo()).matches("\\d{6}");
        assertThat(enviado.vigencia()).isEqualTo(Duration.ofMinutes(10));
        assertThat(desafio.entregaPorCorreoConfirmada(usuario)).isTrue();

        assertThat(desafio.validar(usuario, "CORREO", enviado.codigo())).isTrue();
        assertThat(desafio.validar(usuario, "CORREO", enviado.codigo())).isFalse();
    }

    @Test
    @DisplayName("correcto: el codigo para confirmar un acto sale diciendo cual, no como codigo para entrar")
    void elDeConfirmarDiceElActo() {
        desafio.emitirPorCorreo(usuario, DESTINO, RETIRO, true);

        assertThat(correo.enviados).hasSize(1);
        assertThat(correo.ultimo().paraConfirmar()).isEqualTo("RETIRO");
        assertThat(correo.ultimo().deAcceso()).isFalse();
    }

    @Test
    @DisplayName("invalido: el codigo del ingreso no confirma una operacion, ni el de una operacion abre la sesion")
    void cadaCodigoParaLoSuyo() {
        desafio.emitir(usuario, "CORREO", DESTINO);
        String deIngreso = correo.ultimo().codigo();
        assertThat(desafio.validarPara(RETIRO, usuario, "CORREO", deIngreso)).isFalse();
        assertThat(desafio.validar(usuario, "CORREO", deIngreso))
                .as("presentarlo en otro lado no lo gasta")
                .isTrue();

        desafio.emitirPorCorreo(usuario, DESTINO, RETIRO, true);
        String deRetiro = correo.ultimo().codigo();
        assertThat(desafio.validar(usuario, "CORREO", deRetiro)).isFalse();
        assertThat(desafio.entregaPorCorreoConfirmada(usuario)).isFalse();
        assertThat(desafio.validarPara(RETIRO, usuario, "CORREO", deRetiro)).isTrue();
    }

    @Test
    @DisplayName("limite: pedirlo de nuevo antes del minuto no manda otro y el que llego sirve")
    void dentroDelMinutoSirveElMismo() {
        desafio.emitir(usuario, "CORREO", DESTINO);
        hora = hora.plusSeconds(59);
        desafio.emitir(usuario, "CORREO", DESTINO);

        assertThat(correo.enviados).hasSize(1);
        assertThat(desafio.entregaPorCorreoConfirmada(usuario)).isTrue();
        assertThat(desafio.validar(usuario, "CORREO", correo.ultimo().codigo())).isTrue();
    }

    @Test
    @DisplayName("limite: pasado el minuto, pedirlo de nuevo reemplaza el codigo anterior")
    void segundoPedidoReemplazaAlPrimero() {
        desafio.emitir(usuario, "CORREO", DESTINO);
        String primero = correo.ultimo().codigo();
        String segundo;
        do {
            hora = hora.plusSeconds(61);
            desafio.emitir(usuario, "CORREO", DESTINO);
            segundo = correo.ultimo().codigo();
        } while (segundo.equals(primero)); // uno en un millon: se pide otro

        assertThat(desafio.validar(usuario, "CORREO", primero)).isFalse();
        hora = hora.plusSeconds(61);
        desafio.emitir(usuario, "CORREO", DESTINO);
        assertThat(desafio.validar(usuario, "CORREO", correo.ultimo().codigo())).isTrue();
    }

    @Test
    @DisplayName("limite: un factor que no viaja (TOTP) no manda ningun correo")
    void totpNoSaleDelProceso() {
        desafio.emitir(usuario, "TOTP", DESTINO);

        assertThat(correo.enviados).isEmpty();
        assertThat(desafio.entregaPorCorreoConfirmada(usuario)).isFalse();
    }

    @Test
    @DisplayName("invalido: si el proveedor falla, el ingreso no se rompe y no queda un codigo vivo")
    void proveedorCaido() {
        correo.fallar(new ResourceAccessException("gmail no responde"));

        assertThatCode(() -> desafio.emitir(usuario, "CORREO", DESTINO)).doesNotThrowAnyException();
        assertThat(correo.enviados).isEmpty();
        assertThat(desafio.entregaPorCorreoConfirmada(usuario)).isFalse();
        assertThat(desafio.validar(usuario, "CORREO", "000000")).isFalse();
    }

    @Test
    @DisplayName("invalido: sin destino no se envia nada y ningun codigo entra")
    void sinDestino() {
        assertThatCode(() -> desafio.emitir(usuario, "CORREO", " ")).doesNotThrowAnyException();

        assertThat(correo.enviados).isEmpty();
        assertThat(desafio.entregaPorCorreoConfirmada(usuario)).isFalse();
        assertThat(desafio.validar(usuario, "CORREO", "123456")).isFalse();
    }
}
