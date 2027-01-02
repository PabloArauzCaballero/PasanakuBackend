package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import bo.aportaya.identidad.aplicacion.CU04StepUp;
import bo.aportaya.identidad.aplicacion.CorreoDelPerfil;
import bo.aportaya.identidad.aplicacion.InvitacionesDeCuenta;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** CU-09 §6 · agregar o cambiar el correo propio, con el rol real del servicio contra PostgreSQL. */
class CU09CorreoDelPerfilTest extends BaseDeCelular {

    private static final String CLAVE = "clave-fuerte-sin-cifras";
    private static final InvitacionesDeCuenta.Origen ORIGEN = new InvitacionesDeCuenta.Origen(
            "10.0.0.7", "prueba", new Traza(UUID.randomUUID().toString()));

    @Autowired
    private CorreoDelPerfil correoDelPerfil;

    @Autowired
    private CU04StepUp stepUp;

    @Test
    @DisplayName("Dada una cuenta sin correo · Cuando lo confirma con su codigo · Entonces queda y se audita")
    void quienSoloTieneCelularAgregaSuCorreo() {
        UUID persona = cuentaSoloConCelular();
        String correoNuevo = nuevoCorreo();
        assertThat(codigoDe(() -> stepUp.abrir("RETIRO", como(persona)))).isEqualTo("AP-CU04-06");

        var pedido = pedirCodigo(persona, correoNuevo, CLAVE);
        correoDelPerfil.confirmar(pedido, correoNuevo, codigoEntregado.get(), ORIGEN, como(persona));

        assertThat(correoDe(persona)).isEqualTo(correoNuevo);
        assertThat(eventos(persona, "identidad.persona_correo_cambiado")).isEqualTo(1);
        verify(correo, never()).avisarCorreoCambiado(anyString());
        // Recien puesto, el correo no sirve todavia para firmar actos con plata.
        assertThat(codigoDe(() -> stepUp.abrir("RETIRO", como(persona)))).isEqualTo("AP-CU09-14");
        // Repetir la confirmacion no cambia nada ni audita dos veces.
        correoDelPerfil.confirmar(pedido, correoNuevo, codigoEntregado.get(), ORIGEN, como(persona));
        assertThat(eventos(persona, "identidad.persona_correo_cambiado")).isEqualTo(1);
    }

    @Test
    @DisplayName("Dada una cuenta con correo · Cuando lo cambia · Entonces se avisa al correo de antes")
    void cambiarAvisaAlCorreoAnterior() {
        UUID persona = cuentaSoloConCelular();
        String primero = nuevoCorreo();
        agregar(persona, primero);
        String segundo = nuevoCorreo();

        agregar(persona, segundo);

        assertThat(correoDe(persona)).isEqualTo(segundo);
        verify(correo).avisarCorreoCambiado(primero);
    }

    @Test
    @DisplayName("Dada una clave equivocada · Cuando pide el codigo · Entonces no sale nada y al insistir espera")
    void sinLaClaveNoSaleNada() {
        UUID persona = cuentaSoloConCelular();
        String destino = nuevoCorreo();
        clearInvocations(correo);

        for (int i = 0; i < 5; i++) {
            assertThat(codigoDe(() -> pedirCodigo(persona, destino, "otra-clave-cualquiera")))
                    .isEqualTo("AP-CU09-01");
        }
        assertThat(codigoDe(() -> pedirCodigo(persona, destino, CLAVE))).isEqualTo("AP-CU04-05");
        verify(correo, never()).enviarCodigo(any(), any(), any());
    }

    @Test
    @DisplayName("Dado un correo de otra cuenta · Cuando lo pide · Entonces recibe lo mismo y nunca lo confirma")
    void unCorreoAjenoRecibeLaMismaRespuesta() {
        UUID duenio = cuentaSoloConCelular();
        String ocupado = nuevoCorreo();
        agregar(duenio, ocupado);
        envejecerEmisionesDe(duenio); // la espera entre codigos del mismo correo no es lo que se prueba
        UUID persona = cuentaSoloConCelular();
        clearInvocations(correo);
        long avisos = avisosDe(duenio);

        var pedido = pedirCodigo(persona, ocupado, CLAVE);

        assertThat(pedido).isNotNull();
        verify(correo, never()).enviarCodigo(any(), any(), any());
        assertThat(avisosDe(duenio)).isEqualTo(avisos + 1);
        assertThat(codigoDe(() -> correoDelPerfil.confirmar(pedido, ocupado, "123456", ORIGEN, como(persona))))
                .isEqualTo("AP-CU01-09");
        assertThat(correoDe(persona)).isNull();
    }

    @Test
    @DisplayName("Dado un codigo de otra cuenta o del alta · Cuando se usa en el perfil · Entonces no sirve")
    void soloSirveElCodigoQuePidioEstaCuenta() {
        UUID persona = cuentaSoloConCelular();
        UUID otra = cuentaSoloConCelular();
        String destino = nuevoCorreo();
        var pedido = pedirCodigo(persona, destino, CLAVE);
        String codigo = codigoEntregado.get();
        String delAltaCorreo = nuevoCorreo();
        var delAltaPublica = solicitar.ejecutar(delAltaCorreo, UUID.randomUUID(), "10.0.0.8", "prueba", delAlta());

        assertThat(codigoDe(() -> correoDelPerfil.confirmar(pedido, destino, codigo, ORIGEN, como(otra))))
                .isEqualTo("AP-CU01-09");
        assertThat(codigoDe(() -> correoDelPerfil.confirmar(
                        delAltaPublica.verificacionId(), delAltaCorreo, codigoEntregado.get(), ORIGEN, como(persona))))
                .isEqualTo("AP-CU01-09");
        assertThat(correoDe(otra)).isNull();
        assertThat(correoDe(persona)).isNull();
    }

    @Test
    @DisplayName("Dado el tope diario por persona · Cuando pide uno mas · Entonces se rechaza aunque sea otro correo")
    void hayTopeDiarioPorPersona() {
        UUID persona = cuentaSoloConCelular();
        for (int i = 0; i < 5; i++) {
            pedirCodigo(persona, nuevoCorreo(), CLAVE);
        }
        assertThat(codigoDe(() -> pedirCodigo(persona, nuevoCorreo(), CLAVE))).isEqualTo("AP-CU09-16");
    }

    @Test
    @DisplayName("Dada una cuenta suspendida · Cuando pide el codigo · Entonces no puede cambiar el correo")
    void unaCuentaSuspendidaNoCambiaSuCorreo() {
        UUID persona = cuentaSoloConCelular();
        dsl.execute("UPDATE identidad.usuario SET estado = 'SUSPENDIDO' WHERE id = ?", persona);
        clearInvocations(correo);

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> pedirCodigo(persona, nuevoCorreo(), CLAVE))
                .isInstanceOf(RuntimeException.class);

        verify(correo, never()).enviarCodigo(any(), any(), any());
    }

    private UUID cuentaSoloConCelular() {
        String telefono = TelefonosDePrueba.unico();
        UUID id = pedirDesde(telefono, "10.0.0." + (telefono.hashCode() & 127), UUID.randomUUID())
                .verificacionId();
        confirmarCon(id, telefono, PasarelaEnMemoria.CODIGO);
        return registrar
                .ejecutar(porWhatsApp(telefono, id, null, "perfil-" + telefono), delAlta())
                .usuarioId();
    }

    private void agregar(UUID persona, String destino) {
        var pedido = pedirCodigo(persona, destino, CLAVE);
        correoDelPerfil.confirmar(pedido, destino, codigoEntregado.get(), ORIGEN, como(persona));
    }

    private UUID pedirCodigo(UUID persona, String destino, String clave) {
        return correoDelPerfil
                .pedirCodigo(destino, clave.toCharArray(), UUID.randomUUID(), ORIGEN, como(persona))
                .verificacionId();
    }

    private static ContextoSesion como(UUID persona) {
        return ContextoSesion.de(
                persona, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }

    private static String nuevoCorreo() {
        return "perfil-" + UUID.randomUUID() + "@ejemplo.bo";
    }

    private String correoDe(UUID persona) {
        return dsl.fetchOne("SELECT correo FROM identidad.usuario WHERE id = ?", persona)
                .get(0, String.class);
    }

    private long eventos(UUID persona, String tipo) {
        return ((Number) dsl.fetchOne(
                                "SELECT count(*) FROM identidad.evento_dominio WHERE agregado_id = ? AND tipo = ?",
                                persona,
                                tipo)
                        .get(0))
                .longValue();
    }
}
