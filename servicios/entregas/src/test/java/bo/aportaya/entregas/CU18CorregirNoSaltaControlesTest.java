package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.entregas.aplicacion.CU18RegistrarCuentaDestino.EntradaRegistro;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-18 · corregir una rechazada no saltea el codigo ni el enfriamiento, y no toca ninguna otra cuenta. Base real, rol real. */
class CU18CorregirNoSaltaControlesTest extends BaseDeCorreccion {

    private static final EntradaRegistro ORIGINAL = con("Banco", "AHORRO", "BOB");

    /** La fila entera, para probar que no cambio nada. */
    private String fila(UUID cuenta) {
        return dslFixtura
                .fetchOne("SELECT c::text FROM entregas.cuenta_bancaria_beneficiario c WHERE id = ?", cuenta)
                .get(0, String.class);
    }

    private void rechazar(Cuenta c) {
        var op = operador();
        decidir(c.cuentaId(), "RECHAZADA", evidencia(op, c.cuentaId()), "r-" + UUID.randomUUID(), op);
    }

    @Test
    @DisplayName(
            "rechaza · el código de una corrección no sirve para otra después de otro rechazo: AP-CU18-18 y nada cambia")
    void codigoDeOtroRechazo() {
        Cuenta c = rechazada();
        String codigo = confirmar(c, CORREGIDA);
        registrar(c, CORREGIDA, codigo);
        // Repetir el mismo pedido sin otro rechazo de por medio devuelve lo que ya esta.
        assertThat(registrar(c, CORREGIDA, codigo).estado()).isEqualTo("EN_REVISION");
        rechazar(c);
        String antes = fila(c.cuentaId());

        falla(() -> registrar(c, CORREGIDA, codigo), "AP-CU18-18");
        falla(() -> registrar(c, CORREGIDA, null), "AP-CU18-17");
        assertThat(fila(c.cuentaId())).isEqualTo(antes);

        assertThat(registrar(c, CORREGIDA, confirmar(c, CORREGIDA)).estado()).isEqualTo("EN_REVISION");
    }

    @Test
    @DisplayName(
            "rechaza · la rechazan entre que se prepara y se registra: sin confirmar ESE rechazo no se pide la revisión")
    void rechazadaMientrasSeRegistra() {
        Cuenta c = pendiente();
        var preparado = confirmadas.prepararRegistro(ORIGINAL, contextoDe(c.titularId()));
        assertThat(preparado.hayQueConfirmar()).isFalse();
        rechazar(c);
        String antes = fila(c.cuentaId());

        falla(
                () -> comoServicio(
                        () -> cuentaCU.registrar(ORIGINAL, preparado.ligadura().clave(), contextoDe(c.titularId()))),
                "AP-CU18-18");
        falla(() -> comoServicio(() -> cuentaCU.registrar(CORREGIDA, contextoDe(c.titularId()))), "AP-CU18-18");
        assertThat(fila(c.cuentaId())).isEqualTo(antes);
    }

    @Test
    @DisplayName(
            "Dada una cuenta VERIFICADA principal y otra RECHAZADA del mismo titular · Cuando corrige la rechazada y otro"
                    + " operador la verifica · Entonces la principal queda igual y la corregida espera su enfriamiento")
    void ajenaALaVerificada() {
        Cuenta principal = pendiente();
        var titular = contextoDe(principal.titularId());
        var op = operador();
        UUID verificada = principal.cuentaId();
        decidir(verificada, "VERIFICADA", evidencia(op, verificada), "v-" + verificada, op);
        var otra = new EntradaRegistro(
                "AHORRO", "Banco", "4099988877", "Titular Sintetico", "6100200", "Titular Sintetico", "6100200", "BOB");
        UUID segunda = comoServicio(() -> cuentaCU.registrar(otra, titular)).cuentaId();
        var c = new Cuenta(segunda, principal.titularId());
        rechazar(c);
        String antes = fila(verificada);

        var bien = new EntradaRegistro(
                "CORRIENTE",
                "Otro banco",
                "4099988877",
                "Titular Sintetico",
                "6100200",
                "Titular Sintetico",
                "6100200",
                "USD");
        registrar(c, bien, confirmar(c, bien));
        assertThat(fila(verificada)).isEqualTo(antes);
        assertThat(datos(segunda)).isEqualTo("Otro banco/CORRIENTE/USD/f/EN_REVISION");
        assertThat(comoServicio(() -> cuentaCU.disponibilidad(segunda, titular)).disponible())
                .isFalse();

        var decision = decidir(segunda, "VERIFICADA", evidencia(op, segunda), "s-" + segunda, op);
        assertThat(decision.disponibleDesde())
                .isAfter(java.time.OffsetDateTime.now().plusHours(23));
        assertThat(comoServicio(() -> cuentaCU.disponibilidad(segunda, titular)).disponible())
                .isFalse();
        assertThat(fila(verificada)).isEqualTo(antes);
    }

    @Test
    @DisplayName(
            "rechaza · con el mismo número, otra persona registra la suya: no alcanza ni ve la rechazada ajena, y el código"
                    + " de una no le sirve a la otra")
    void cuentaDeOtraPersona() {
        Cuenta c = rechazada();
        String antes = fila(c.cuentaId());
        var intruso = contextoDe(fixtura.usuario());
        String codigoAjeno = confirmar(c, CORREGIDA);

        falla(() -> confirmadas.registrar(CORREGIDA, Optional.of(codigoAjeno), intruso), "AP-CU18-18");
        var preparado = confirmadas.prepararRegistro(CORREGIDA, intruso);
        String suyo = emisor.deCuenta(
                intruso.usuarioId(),
                "CUENTA_DESTINO",
                EmisorDeEvidenciaDeOperador.AUD,
                preparado.ligadura().huella(),
                true,
                300);
        var suya = confirmadas.registrar(CORREGIDA, Optional.of(suyo), intruso);

        assertThat(suya.cuentaId()).isNotEqualTo(c.cuentaId());
        assertThat(suya.estado()).isEqualTo("PENDIENTE");
        assertThat(fila(c.cuentaId())).isEqualTo(antes);
    }
}
