package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.entregas.aplicacion.CU18RegistrarCuentaDestino.EntradaRegistro;
import bo.aportaya.entregas.aplicacion.CU18RegistrarCuentaDestino.SalidaRegistro;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H1.S2.M3 · BOLA sobre la cuenta de destino: la cuenta es de su titular. Otro usuario, con permiso
 * {@code BILLETERA_OPERAR} y token válido, no puede verificarla, consultar su disponibilidad ni designarla principal.
 */
class AislamientoDeCuentaDestinoTest extends BaseDeEntregas {

    private static final String NOMBRE = "Titular Sintetico Uno";
    private static final String DOCUMENTO = "7000001";

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private SalidaRegistro registrarDe(ContextoSesion ctx) {
        String numero = "40" + (10_000_000 + (int) (System.nanoTime() % 80_000_000));
        var entrada =
                new EntradaRegistro("AHORRO", "Banco de Prueba", numero, NOMBRE, DOCUMENTO, NOMBRE, DOCUMENTO, "BOB");
        return transaccion.execute(t -> cuentaCU.registrar(entrada, ctx));
    }

    @Test
    @DisplayName("correcto: el titular consulta la disponibilidad y designa su cuenta principal")
    void titularOpera() {
        ContextoSesion titular = contextoDe(fixtura.usuario());
        SalidaRegistro cuenta = registrarDe(titular);

        var disponibilidad = transaccion.execute(t -> cuentaCU.disponibilidad(cuenta.cuentaId(), titular));
        assertThat(disponibilidad.motivo()).isNotBlank();
        boolean designada = transaccion.execute(t -> cuentaCU.designarPrincipal(cuenta.cuentaId(), titular));
        assertThat(designada).isTrue();
    }

    @Test
    @DisplayName("inválido: otro usuario no verifica, no consulta ni designa la cuenta ajena")
    void otroUsuarioNoOpera() {
        ContextoSesion titular = contextoDe(fixtura.usuario());
        ContextoSesion intruso = contextoDe(fixtura.usuario());
        SalidaRegistro cuenta = registrarDe(titular);
        UUID id = cuenta.cuentaId();
        int principalesAntes = contar(
                "SELECT count(*)::int FROM entregas.cuenta_bancaria_beneficiario WHERE usuario_id = ? AND es_principal",
                titular.usuarioId());

        assertThatThrownBy(() -> transaccion.execute(t -> cuentaCU.verificar(id, "MICRODEPOSITO", intruso)))
                .isInstanceOf(ErrorDeNegocio.class);
        assertThatThrownBy(() -> transaccion.execute(t -> cuentaCU.disponibilidad(id, intruso)))
                .isInstanceOf(ErrorDeNegocio.class);
        assertThatThrownBy(() -> transaccion.execute(t -> cuentaCU.designarPrincipal(id, intruso)))
                .isInstanceOf(ErrorDeNegocio.class);

        // Y la cuenta del titular quedó como estaba: el intruso no cambió cuál es la principal.
        assertThat(contar(
                        "SELECT count(*)::int FROM entregas.cuenta_bancaria_beneficiario WHERE usuario_id = ? AND es_principal",
                        titular.usuarioId()))
                .isEqualTo(principalesAntes);
    }

    @Test
    @DisplayName("límite: una cuenta que no existe responde igual que una ajena, sin revelar cuál es")
    void inexistenteIgualQueAjena() {
        ContextoSesion titular = contextoDe(fixtura.usuario());
        ContextoSesion intruso = contextoDe(fixtura.usuario());
        UUID ajena = registrarDe(titular).cuentaId();
        UUID inexistente = UUID.randomUUID();

        Throwable porAjena = org.assertj.core.api.Assertions.catchThrowable(
                () -> transaccion.execute(t -> cuentaCU.disponibilidad(ajena, intruso)));
        Throwable porInexistente = org.assertj.core.api.Assertions.catchThrowable(
                () -> transaccion.execute(t -> cuentaCU.disponibilidad(inexistente, intruso)));
        assertThat(porAjena).isInstanceOf(ErrorDeNegocio.class);
        assertThat(porInexistente).isInstanceOf(ErrorDeNegocio.class);
        assertThat(((ErrorDeNegocio) porAjena).codigo()).isEqualTo(((ErrorDeNegocio) porInexistente).codigo());
    }
}
