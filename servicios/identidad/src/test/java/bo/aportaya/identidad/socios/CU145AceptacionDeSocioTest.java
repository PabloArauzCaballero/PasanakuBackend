package bo.aportaya.identidad.socios;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.identidad.dominio.AlcanceDeCuenta;
import bo.aportaya.plataforma.web.clientes.CodigoTotp;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * MKT Ola 2 · CU-145 (lado identidad): la persona del socio acepta la invitacion con el flujo existente
 * (consultar / iniciar factor / completar) y TOTP obligatorio; vencido, usado u otro proposito → AP-CU09-04 (L3.H1.M2).
 */
class CU145AceptacionDeSocioTest extends BaseDeInvitacionDeSocio {

    private UUID invitado;

    private String invitarYTomarElToken() {
        String correoDeLaPersona = correoNuevo();
        invitado = usuario(correoDeLaPersona);
        invitar(UUID.randomUUID(), correoDeLaPersona);
        return correo.ultimoToken();
    }

    @Test
    @DisplayName("Dada una invitacion de socio vigente · Cuando la persona la consulta, enrola TOTP y elige su clave ·"
            + " Entonces queda con credencial y factor confirmado, el token CONSUMIDO y el enlace no sirve otra vez")
    void aceptaConTotp() {
        String token = invitarYTomarElToken();

        var consulta = transaccion.execute(e -> aceptacion.verificarVigencia(token, origen()));
        assertThat(consulta.alcance()).isEqualTo(AlcanceDeCuenta.ALTA);
        var inicio = transaccion.execute(e -> aceptacion.iniciarFactor(token, origen()));
        String codigo = CodigoTotp.de(inicio.semillaBase32(), Instant.now());
        var resultado = completar(token, "una-clave-larga-del-socio-1", inicio.factorId(), codigo);

        assertThat(resultado.exito()).isTrue();
        assertThat(estadosDeTokensDeSocio(invitado)).containsExactly("CONSUMIDO");
        assertThat(hasheador.coincide(
                        "una-clave-larga-del-socio-1".toCharArray(),
                        dsl.fetchOne(
                                        "SELECT hash_contrasena FROM identidad.credencial_acceso WHERE usuario_id = ?",
                                        invitado)
                                .get(0, String.class)))
                .isTrue();
        assertThat(dsl.fetchCount(
                        org.jooq.impl.DSL.table("identidad.factor_mfa"),
                        org.jooq
                                .impl
                                .DSL
                                .field("usuario_id")
                                .eq(invitado)
                                .and(org.jooq.impl.DSL.field("confirmado_en").isNotNull())))
                .isEqualTo(1);
        assertThat(rolesVivos(invitado)).containsExactly("ANUNCIANTE");

        var segunda = completar(token, "otra-clave-larga-del-socio-2", inicio.factorId(), codigo);
        assertThat(segunda.exito()).isFalse();
        assertThat(segunda.rechazo().codigo().valor()).isEqualTo("AP-CU09-04");
        assertThat(rechazoDeConsultar(token)).isEqualTo("AP-CU09-04");
    }

    @Test
    @DisplayName("Dada una invitacion de socio · Cuando se intenta completar SIN TOTP · Entonces se rechaza y el token"
            + " sigue sin consumir (el factor es obligatorio)")
    void sinTotpNoCompleta() {
        String token = invitarYTomarElToken();

        var resultado = completar(token, "una-clave-larga-del-socio-3", null, null);

        assertThat(resultado.exito()).isFalse();
        assertThat(estadosDeTokensDeSocio(invitado)).containsExactly("EMITIDO");
        assertThat(hasheador.coincide(
                        "una-clave-larga-del-socio-3".toCharArray(),
                        dsl.fetchOne(
                                        "SELECT hash_contrasena FROM identidad.credencial_acceso WHERE usuario_id = ?",
                                        invitado)
                                .get(0, String.class)))
                .as("la clave no cambia si falta el factor")
                .isFalse();
    }

    @Test
    @DisplayName("Dada una invitacion de socio VENCIDA · Cuando se consulta, enrola o completa · Entonces AP-CU09-04")
    void vencida() {
        String token = invitarYTomarElToken();
        dsl.execute(
                """
                UPDATE identidad.token_verificacion SET expira_en = now() - interval '1 minute'
                WHERE usuario_id = ? AND proposito = 'INVITACION_SOCIO'
                """,
                invitado);

        assertThat(rechazoDeConsultar(token)).isEqualTo("AP-CU09-04");
        assertThat(rechazoDeIniciarFactor(token)).isEqualTo("AP-CU09-04");
        assertThat(completar(token, "una-clave-larga-del-socio-4", null, "123456")
                        .rechazo()
                        .codigo()
                        .valor())
                .isEqualTo("AP-CU09-04");
    }

    @Test
    @DisplayName("Dado un token de OTRO proposito con el mismo valor firmado · Entonces la lectura del socio no lo"
            + " acepta: AP-CU09-04")
    void otroProposito() {
        String token = invitarYTomarElToken();
        dsl.execute(
                """
                UPDATE identidad.token_verificacion SET proposito = 'INVITACION_GRUPO'
                WHERE usuario_id = ? AND proposito = 'INVITACION_SOCIO'
                """,
                invitado);

        assertThat(rechazoDeConsultar(token)).isEqualTo("AP-CU09-04");
        assertThat(rechazoDeIniciarFactor(token)).isEqualTo("AP-CU09-04");
    }

    @Test
    @DisplayName("Dado un token reemplazado por una nueva invitacion · Entonces el viejo ya no sirve (AP-CU09-04) y el"
            + " nuevo si")
    void reemplazado() {
        String viejo = invitarYTomarElToken();
        invitar(
                UUID.randomUUID(),
                dsl.fetchOne("SELECT correo FROM identidad.usuario WHERE id = ?", invitado)
                        .get(0, String.class));
        String nuevo = correo.ultimoToken();

        assertThat(rechazoDeConsultar(viejo)).isEqualTo("AP-CU09-04");
        assertThat(rechazoDeConsultar(nuevo)).isEqualTo("SIN RECHAZO");
    }

    @Test
    @DisplayName("Dado un token inventado · Entonces AP-CU09-04, igual que vencido o usado (no se distingue)")
    void inventado() {
        assertThat(rechazoDeConsultar("token-inventado-que-no-existe-en-la-base"))
                .isEqualTo("AP-CU09-04");
    }
}
