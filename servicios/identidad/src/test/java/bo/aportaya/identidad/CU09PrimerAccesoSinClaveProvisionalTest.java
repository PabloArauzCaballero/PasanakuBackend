package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.identidad.dominio.AlcanceDeCuenta;
import bo.aportaya.identidad.infraestructura.UsuarioRepositorio;
import bo.aportaya.plataforma.web.clientes.CodigoTotp;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * F1.L4.M04 · el alta de un operador NO deja clave provisional: la persona abre su invitacion de un solo uso, elige su
 * clave y enrola su TOTP, y es ahi cuando nace su credencial. Contra PostgreSQL real; datos sinteticos.
 */
class CU09PrimerAccesoSinClaveProvisionalTest extends BaseDeCuentaDeOperador {

    /** Un operador exactamente como lo deja el alta: usuario, personal interno y rol, sin credencial. */
    private UUID operadorRecienDadoDeAlta(String telefono) {
        UUID operador = operadorConClaveInutilizable(telefono);
        siembra.execute("DELETE FROM identidad.credencial_acceso WHERE usuario_id = ?", operador);
        return operador;
    }

    private boolean tieneCredencial(UUID usuario) {
        return transaccion.execute(e -> new UsuarioRepositorio()
                .hashDeCredencial(TransaccionesDePrueba.comoDueno(siembra), usuario)
                .isPresent());
    }

    @Test
    @DisplayName(
            "Dado un operador recien dado de alta sin credencial · Cuando abre su invitacion, elige su clave y confirma el TOTP · Entonces nace su credencial · Y el enlace queda usado")
    void primerAccesoCreaLaCredencial() {
        UUID operador = operadorRecienDadoDeAlta("+59176200101");
        emitir(operador, AlcanceDeCuenta.ALTA);
        String token = correo.ultimoToken();
        assertThat(tieneCredencial(operador)).isFalse();

        var inicio = transaccion.execute(e -> invitaciones.iniciarFactor(token, origen()));
        String codigo = CodigoTotp.de(inicio.semillaBase32(), Instant.now());
        var resultado = completar(token, "una-clave-larga-del-operador-7", null, inicio.factorId(), codigo);

        assertThat(resultado.exito()).isTrue();
        assertThat(tieneCredencial(operador)).isTrue();
        assertThat(hasheador.coincide("una-clave-larga-del-operador-7".toCharArray(), hashDe(operador)))
                .isTrue();
        assertThat(siembra.fetchValue(
                        "SELECT requiere_cambio FROM identidad.credencial_acceso WHERE usuario_id = ?", operador))
                .isEqualTo(false);
        assertThat(siembra.fetchValue(
                        "SELECT debe_cambiar_contrasena FROM identidad.usuario_interno WHERE usuario_id = ?", operador))
                .isEqualTo(false);
        assertThat(factorConfirmadoDe(operador)).isEqualTo(1);
        assertThat(respaldosDe(operador)).isEqualTo(10);

        var segunda = completar(token, "otra-clave-larga-del-operador-8", null, inicio.factorId(), codigo);
        assertThat(segunda.exito()).isFalse();
        assertThat(segunda.rechazo().codigo().valor()).isEqualTo("AP-CU09-04");
    }

    @Test
    @DisplayName(
            "Dado un operador sin credencial · Cuando abre su invitacion con una clave debil · Entonces no se consume el enlace ni se crea credencial")
    void claveDebilNoCreaNada() {
        UUID operador = operadorRecienDadoDeAlta("+59176200102");
        emitir(operador, AlcanceDeCuenta.ALTA);
        String token = correo.ultimoToken();
        var inicio = transaccion.execute(e -> invitaciones.iniciarFactor(token, origen()));
        String codigo = CodigoTotp.de(inicio.semillaBase32(), Instant.now());

        var debil = completar(token, "corta", null, inicio.factorId(), codigo);

        assertThat(debil.exito()).isFalse();
        assertThat(tieneCredencial(operador)).isFalse();
        var buena = completar(token, "una-clave-larga-del-operador-9", null, inicio.factorId(), codigo);
        assertThat(buena.exito()).isTrue();
        assertThat(tieneCredencial(operador)).isTrue();
    }

    @Test
    @DisplayName(
            "Dado un enlace vencido, falso o de otro proposito · Cuando se intenta completar el primer acceso · Entonces no se crea credencial y se responde lo mismo")
    void enlacesInvalidos() {
        UUID operador = operadorRecienDadoDeAlta("+59176200103");
        emitir(operador, AlcanceDeCuenta.ALTA);
        String vencido = correo.ultimoToken();
        siembra.execute(
                "UPDATE identidad.token_verificacion SET expira_en = now() - interval '1 second' WHERE usuario_id = ?",
                operador);
        UUID otroOperador = operadorRecienDadoDeAlta("+59176200104");
        emitir(otroOperador, AlcanceDeCuenta.CLAVE);
        String deOtroProposito = correo.ultimoToken();
        String falso = "token-que-nadie-emitio-0123456789";

        for (String token : new String[] {vencido, falso}) {
            var resultado = completar(token, "una-clave-larga-del-operador-1", null, UUID.randomUUID(), "000000");
            assertThat(resultado.exito()).as("token %s", token.substring(0, 5)).isFalse();
            assertThat(resultado.rechazo().codigo().valor()).isEqualTo("AP-CU09-04");
        }
        // El enlace de recuperacion de la clave no sirve para el primer acceso (enrolar el factor): mismo mensaje.
        assertThat(rechazoDeEnrolar(deOtroProposito)).isEqualTo(rechazoDeConsultar(vencido));
        assertThat(tieneCredencial(operador)).isFalse();
        assertThat(tieneCredencial(otroOperador)).isFalse();
    }
}
