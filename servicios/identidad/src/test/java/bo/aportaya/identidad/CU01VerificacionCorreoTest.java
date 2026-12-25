package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Prueba el recorrido real: emitir, rechazar, confirmar y crear una sola cuenta. */
class CU01VerificacionCorreoTest extends BaseDeCorreoDelAlta {

    @Test
    @DisplayName(
            "Dado un correo al que ya se le emitió un código de verificación · Cuando se confirma con un código incorrecto y después con el correcto · Entonces el incorrecto no confirma y suma un intento fallido · Y el correcto consume la verificación y habilita exactamente un alta con ese correo · Y pedir otro código para otro correo con la misma clave de idempotencia se rechaza · Y reutilizar la verificación para dar de alta otro correo se rechaza sin crear usuario")
    void recorridoCompleto() {
        String sufijo = UUID.randomUUID().toString().substring(0, 8);
        String destino = "alta-" + sufijo + "@example.com";
        ContextoSesion contexto = contexto();
        UUID idempotencia = UUID.randomUUID();
        var emitida = solicitar.ejecutar(destino, idempotencia, "127.0.0.1", "prueba-integracion", contexto);

        assertThat(codigoEntregado.get()).matches("\\d{6}");
        assertThatThrownBy(() -> solicitar.ejecutar(
                        "otro-" + destino, idempotencia, "127.0.0.1", "prueba-integracion", contexto))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("otro correo");
        String incorrecto = codigoEntregado.get().equals("999999") ? "000000" : "999999";
        assertThatThrownBy(() -> confirmar.ejecutar(
                        emitida.verificacionId(), destino, incorrecto, "127.0.0.1", "prueba-integracion", contexto))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("no es correcto");
        assertThat(intentosFallidos(emitida.verificacionId())).isEqualTo(1);
        assertThat(estado(emitida.verificacionId())).isEqualTo("ENVIADO");

        confirmar.ejecutar(
                emitida.verificacionId(), destino, codigoEntregado.get(), "127.0.0.1", "prueba-integracion", contexto);
        assertThat(estado(emitida.verificacionId())).isEqualTo("CONSUMIDO");

        // Quien pregunta es kyc: con el correo confirmado pasa, con otro correo no.
        var kyc = bo.aportaya.plataforma.dominio.ContextoSesion.de(UUID.randomUUID(), "BACKOFFICE", contexto.traza());
        comprobar.ejecutar(emitida.verificacionId(), destino, kyc);
        assertThatThrownBy(() -> comprobar.ejecutar(emitida.verificacionId(), "otra@example.test", kyc))
                .hasMessageContaining("no corresponde a un correo confirmado");

        var creada = registrar.ejecutar(entrada(destino, emitida.verificacionId(), sufijo), contexto);
        assertThat(creada.usuarioId()).isNotNull();
        assertThat(usuarioDelToken(emitida.verificacionId())).isEqualTo(creada.usuarioId());

        String otroDestino = "otro-" + sufijo + "@example.com";
        long antes = usuariosConCorreo(otroDestino);
        assertThatThrownBy(() -> registrar.ejecutar(
                        entrada(otroDestino, emitida.verificacionId(), "z" + sufijo.substring(1)), contexto))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("Confirma el codigo correcto");
        assertThat(usuariosConCorreo(otroDestino)).isEqualTo(antes);
    }
}
