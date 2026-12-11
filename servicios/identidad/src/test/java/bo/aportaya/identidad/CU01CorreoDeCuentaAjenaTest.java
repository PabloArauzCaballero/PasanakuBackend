package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * F1.L4.M13 · el codigo de correo del alta no dice si el correo ya tiene cuenta: misma respuesta, aviso al dueno con tope
 * y un codigo preparado que nadie conoce.
 */
class CU01CorreoDeCuentaAjenaTest extends BaseDeCorreoDelAlta {

    @Test
    @DisplayName(
            "Dado un correo que ya tiene cuenta · Cuando se pide el código para ese correo · Entonces la respuesta es la de un correo libre (mismo estado y forma) · Y no se envía ningún correo a quien escribe · Y el dueño recibe su aviso · Y el código que se preparó no se puede confirmar")
    void correoConCuentaRecibeLaMismaRespuestaYElDuenioElAviso() {
        String sufijo = UUID.randomUUID().toString().substring(0, 8);
        String destino = "repetido-" + sufijo + "@example.com";
        ContextoSesion contexto = contexto();
        var emitida = solicitar.ejecutar(destino, UUID.randomUUID(), "127.0.0.1", "prueba-integracion", contexto);
        confirmar.ejecutar(
                emitida.verificacionId(), destino, codigoEntregado.get(), "127.0.0.1", "prueba-integracion", contexto);
        var cuenta = registrar.ejecutar(entrada(destino, emitida.verificacionId(), sufijo), contexto);
        codigoEntregado.set(null);
        long avisosAntes = avisosDe(cuenta.usuarioId());
        // El cooldown y el tope por hora valen igual para un correo con cuenta que para uno libre: se vencen moviendo
        // las emisiones anteriores dos dias atras.
        envejecerEmisionesDe(cuenta.usuarioId());

        var repetida = solicitar.ejecutar(destino, UUID.randomUUID(), "127.0.0.1", "prueba-integracion", contexto);
        assertThat(codigoEntregado.get())
                .as("a quien escribe no se le manda el codigo")
                .isNull();
        assertThat(repetida.verificacionId()).isNotNull();
        assertThat(repetida.destinoEnmascarado()).isEqualTo(emitida.destinoEnmascarado());
        assertThat(repetida.expiraEn()).isNotNull();
        assertThat(avisosDe(cuenta.usuarioId())).isEqualTo(avisosAntes + 1);
        // El codigo que se preparo para el aviso no lo conoce nadie: confirmar con cualquier valor falla igual que un
        // codigo equivocado de un correo libre.
        assertThatThrownBy(() -> confirmar.ejecutar(
                        repetida.verificacionId(), destino, "000000", "127.0.0.1", "prueba-integracion", contexto))
                .isInstanceOf(ErrorDeNegocio.class);

        String libre = "libre-" + sufijo + "@example.com";
        var delLibre = solicitar.ejecutar(libre, UUID.randomUUID(), "127.0.0.1", "prueba-integracion", contexto);
        assertThat(codigoEntregado.get()).matches("\\d{6}");
        assertThat(delLibre.expiraEn()).isNotNull();
        assertThat(delLibre.destinoEnmascarado()).isNotBlank();
    }

    @Test
    @DisplayName(
            "Dado un dueño al que ya se le avisó el tope del día · Cuando alguien pide más códigos para su correo · Entonces no recibe más avisos y la respuesta de quien escribe sigue igual")
    void elAvisoAlDuenioTieneTopePorDia() {
        String sufijo = UUID.randomUUID().toString().substring(0, 8);
        String destino = "tope-" + sufijo + "@example.com";
        ContextoSesion contexto = contexto();
        var emitida = solicitar.ejecutar(destino, UUID.randomUUID(), "127.0.0.1", "prueba-integracion", contexto);
        confirmar.ejecutar(
                emitida.verificacionId(), destino, codigoEntregado.get(), "127.0.0.1", "prueba-integracion", contexto);
        var cuenta = registrar.ejecutar(entrada(destino, emitida.verificacionId(), sufijo), contexto);
        long antes = avisosDe(cuenta.usuarioId());
        int tope = 3;
        for (int i = 0; i < tope + 4; i++) {
            envejecerEmisionesDe(cuenta.usuarioId());
            dsl.execute(
                    """
                    UPDATE identidad.token_verificacion SET emitido_en = emitido_en - interval '2 days'
                    WHERE usuario_id IS NULL AND destino_enmascarado = ?
                    """,
                    emitida.destinoEnmascarado());
            var r = solicitar.ejecutar(destino, UUID.randomUUID(), "127.0.0.1", "prueba-integracion", contexto);
            assertThat(r.verificacionId()).isNotNull();
        }
        assertThat(avisosDe(cuenta.usuarioId()) - antes).isEqualTo(tope);
    }

    @Test
    @DisplayName(
            "Dado un código de verificación pedido por otra persona para otro correo · Cuando se intenta confirmar con mi correo y el código que me llegó a mí · Entonces se rechaza y el código ajeno no se consume")
    void elCodigoDeOtraPersonaNoSirveConMiCorreo() {
        String sufijo = UUID.randomUUID().toString().substring(0, 8);
        String mio = "mio-" + sufijo + "@example.com";
        String ajeno = "ajeno-" + sufijo + "@example.com";
        ContextoSesion contexto = contexto();
        var delAjeno = solicitar.ejecutar(ajeno, UUID.randomUUID(), "127.0.0.1", "prueba-integracion", contexto);
        String codigoAjeno = codigoEntregado.get();
        solicitar.ejecutar(mio, UUID.randomUUID(), "127.0.0.1", "prueba-integracion", contexto);
        String codigoMio = codigoEntregado.get();
        assertThat(codigoMio).isNotEqualTo(codigoAjeno);

        // La verificacion es de OTRA persona: con mi correo no se confirma, aunque el codigo que pongo sea el mio.
        assertThatThrownBy(() -> confirmar.ejecutar(
                        delAjeno.verificacionId(), mio, codigoMio, "127.0.0.1", "prueba-integracion", contexto))
                .isInstanceOf(ErrorDeNegocio.class);
        assertThat(estado(delAjeno.verificacionId())).isNotEqualTo("CONSUMIDO");
    }

    @Test
    @DisplayName(
            "rechaza: un alta con un teléfono ya registrado y un código de correo sin confirmar falla igual que con un dato libre (AP-CU01-11) y no delata la cuenta")
    void unaAltaConDatoRegistradoYCorreoSinConfirmarFallaComoUnaLibre() {
        String sufijo = UUID.randomUUID().toString().substring(0, 8);
        String correoDelDuenio = "duenio-" + sufijo + "@example.com";
        ContextoSesion contexto = contexto();
        var emitida = solicitar.ejecutar(correoDelDuenio, UUID.randomUUID(), "127.0.0.1", "prueba", contexto);
        confirmar.ejecutar(
                emitida.verificacionId(), correoDelDuenio, codigoEntregado.get(), "127.0.0.1", "prueba", contexto);
        registrar.ejecutar(entrada(correoDelDuenio, emitida.verificacionId(), sufijo), contexto);

        // Otra persona: MISMO telefono y documento (derivados del sufijo) pero otro correo, con su codigo pedido y SIN
        // confirmar. Con un dato libre esto es AP-CU01-11; con uno registrado tiene que ser exactamente lo mismo.
        String otroCorreo = "otra-" + sufijo + "@example.com";
        var sinConfirmar = solicitar.ejecutar(otroCorreo, UUID.randomUUID(), "127.0.0.1", "prueba", contexto);
        assertThatThrownBy(
                        () -> registrar.ejecutar(entrada(otroCorreo, sinConfirmar.verificacionId(), sufijo), contexto))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU01-11"));
    }
}
