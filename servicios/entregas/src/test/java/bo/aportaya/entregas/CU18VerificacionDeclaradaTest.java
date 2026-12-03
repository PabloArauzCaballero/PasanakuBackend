package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.entregas.aplicacion.CU18RegistrarCuentaDestino.EntradaRegistro;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * R10-02 (REV-10, B-48) · una autodeclaracion NUNCA verifica (regla 91.3.3), con el ROL REAL {@code svc_entregas}: el
 * pedido del titular queda registrado con su metodo y la cuenta sigue PENDIENTE, sin evento de verificada y sin poder
 * recibir un desembolso. Quien verifica (proveedor, micro-deposito o soporte con cuatro ojos) es DECISION_REQUIRED.
 */
class CU18VerificacionDeclaradaTest extends BaseDeEntregas {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private static <T> T comoServicio(Supplier<T> acto) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_entregas");
            return acto.get();
        });
    }

    private UUID registrada(ContextoSesion ctx) {
        return comoServicio(() -> cuentaCU.registrar(
                        new EntradaRegistro(
                                "AHORRO",
                                "Banco de Prueba",
                                "4055566677",
                                "Titular Sintetico",
                                "6100200",
                                "Titular Sintetico",
                                "6100200",
                                "BOB"),
                        ctx))
                .cuentaId();
    }

    private String estadoDe(UUID cuenta) {
        return dslFixtura
                .fetchOne("SELECT estado_verificacion FROM entregas.cuenta_bancaria_beneficiario WHERE id = ?", cuenta)
                .get(0, String.class);
    }

    @Test
    @DisplayName(
            "rls · INVALIDO · el titular declara su cuenta (cualquier metodo): queda PENDIENTE, sin evento de verificada")
    void declararNoVerifica() {
        UUID usuario = fixtura.usuario();
        ContextoSesion ctx = contextoDe(usuario);
        UUID cuenta = registrada(ctx);

        var salida = comoServicio(() -> cuentaCU.verificar(cuenta, "MICRODEPOSITO", ctx));

        assertThat(salida.estado()).isEqualTo("PENDIENTE");
        assertThat(salida.disponibleDesde()).isNull();
        assertThat(estadoDe(cuenta)).isEqualTo("PENDIENTE");
        assertThat(contar(
                        "SELECT count(*)::int FROM entregas.evento_dominio WHERE tipo = 'entregas.cuenta_destino_verificada' AND agregado_id = ?",
                        cuenta))
                .isZero();
        var disponibilidad = comoServicio(() -> cuentaCU.disponibilidad(cuenta, ctx));
        assertThat(disponibilidad.disponible()).isFalse();
    }

    @Test
    @DisplayName("rls · INVALIDO · un metodo que CU-18 no define (DECLARACION_TITULAR): AP-CU18-07 y nada cambia")
    void metodoNoDefinido() {
        UUID usuario = fixtura.usuario();
        ContextoSesion ctx = contextoDe(usuario);
        UUID cuenta = registrada(ctx);

        assertThatThrownBy(() -> comoServicio(() -> cuentaCU.verificar(cuenta, "DECLARACION_TITULAR", ctx)))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU18-07"));
        assertThat(estadoDe(cuenta)).isEqualTo("PENDIENTE");
    }

    @Test
    @DisplayName(
            "rls · LIMITE · pedir dos veces: el pedido se registra una vez (esNueva false) y la cuenta sigue PENDIENTE")
    void pedirDosVeces() {
        UUID usuario = fixtura.usuario();
        ContextoSesion ctx = contextoDe(usuario);
        UUID cuenta = registrada(ctx);

        var primera = comoServicio(() -> cuentaCU.verificar(cuenta, "COMPROBANTE", ctx));
        var segunda = comoServicio(() -> cuentaCU.verificar(cuenta, "COMPROBANTE", ctx));

        assertThat(primera.esNueva()).isTrue();
        assertThat(segunda.esNueva()).isFalse();
        assertThat(estadoDe(cuenta)).isEqualTo("PENDIENTE");
        assertThat(dslFixtura
                        .fetchOne(
                                "SELECT metodo_verificacion FROM entregas.cuenta_bancaria_beneficiario WHERE id = ?",
                                cuenta)
                        .get(0, String.class))
                .isEqualTo("COMPROBANTE");
    }
}
