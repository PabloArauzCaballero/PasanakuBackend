package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import bo.aportaya.identidad.aplicacion.ConsumirInvitacion;
import bo.aportaya.identidad.aplicacion.EmitirAcceso;
import bo.aportaya.identidad.infraestructura.AccesosRepositorio;
import bo.aportaya.identidad.infraestructura.EmisorDeAcceso;
import bo.aportaya.identidad.infraestructura.UsuarioRepositorio;
import bo.aportaya.identidad.web.InvitacionesController;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/**
 * CU-69 con el token que identidad emite DE VERDAD a la cuenta de servicio de grupos, contra PostgreSQL real: el rol del
 * token es el piso de la sesion y SERVICIO_GRUPOS viaja en los permisos. Un token armado a mano no prueba eso.
 */
class CU69CuentaDeServicioTest extends BaseDeCU04 {

    private static final UUID TOKEN = UUID.randomUUID();
    private static final UUID QUIEN_INVITA = UUID.randomUUID();

    private final EmisorDeAcceso emisor = new EmisorDeAcceso("", "");
    private final ConsumirInvitacion consumo = mock(ConsumirInvitacion.class);
    private final SesionDeLaPeticion sesion = new SesionDeLaPeticion();
    private final InvitacionesController controlador = mock(
            InvitacionesController.class,
            withSettings()
                    .useConstructor(consumo, sesion, mock(HttpServletRequest.class))
                    .defaultAnswer(CALLS_REAL_METHODS));

    @BeforeEach
    void rolDelServicio() {
        // La base efimera no trae las semillas operativas.
        siembra.execute(
                """
                INSERT INTO identidad.rol (id, codigo, nombre, ambito, es_sistema)
                VALUES (gen_random_uuid(), 'SERVICIO_GRUPOS', 'Identidad de servicio: grupos', 'GLOBAL', true)
                ON CONFLICT (codigo) DO NOTHING
                """);
    }

    @AfterEach
    void sinSesion() {
        SecurityContextHolder.clearContext();
    }

    private void ingresar(UUID usuario, String rolDeSesion) throws Exception {
        UUID abierta = fixtura.sesionAbierta(usuario);
        var emitir = new EmitirAcceso(
                new Datos(dsl), new AccesosRepositorio(), emisor, Reloj.delSistema(), new UsuarioRepositorio());
        var acceso = transaccion.execute(e -> emitir.ejecutar(usuario, rolDeSesion, "SIMPLIFICADA", null, abierta));
        var publica = (RSAKey) JWKSet.parse(emisor.jwks()).getKeys().get(0);
        var token =
                NimbusJwtDecoder.withPublicKey(publica.toRSAPublicKey()).build().decode(acceso.token());
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(token));
    }

    @Test
    @DisplayName("cuadre: con el token real de la cuenta de servicio de grupos, actua a nombre de quien invita")
    void elTokenRealDeGruposActuaANombreDeQuienInvita() throws Exception {
        UUID cuenta = participanteConCredencial(TelefonosDePrueba.unico());
        fixtura.factor(cuenta, "TOTP", true, true);
        fixtura.asignarRol(
                cuenta,
                siembra.fetchSingle("SELECT id FROM identidad.rol WHERE codigo = 'SERVICIO_GRUPOS'")
                        .get(0, UUID.class));
        ingresar(cuenta, "BACKOFFICE");
        assertThat(sesion.actual().rol())
                .as("el rol del token no es el del servicio")
                .isNotEqualTo("SERVICIO_GRUPOS");
        when(consumo.revocar(any(), any())).thenReturn(true);

        assertThat(controlador
                        .revocarInvitacion(TOKEN, QUIEN_INVITA)
                        .getStatusCode()
                        .value())
                .isEqualTo(204);

        verify(consumo).revocar(eq(TOKEN), argThat(c -> QUIEN_INVITA.equals(c.usuarioId())));
    }

    @Test
    @DisplayName("rechaza: con el token real de una persona no se nombra a nadie, ni a ella misma")
    void elTokenRealDeUnaPersonaNoNombraANadie() throws Exception {
        UUID persona = participanteConCredencial(TelefonosDePrueba.unico());
        ingresar(persona, "PARTICIPANTE");

        for (UUID nombrada : new UUID[] {QUIEN_INVITA, persona}) {
            assertThatThrownBy(() -> controlador.revocarInvitacion(TOKEN, nombrada))
                    .isInstanceOf(AccessDeniedException.class);
        }
        verifyNoInteractions(consumo);
    }
}
