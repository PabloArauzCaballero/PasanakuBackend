package bo.aportaya.identidad.socios;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.identidad.infraestructura.PlantillaCorreoDeInvitacion;
import bo.aportaya.identidad.socios.aplicacion.InvitacionesDeSocio;
import bo.aportaya.identidad.socios.dominio.PersonaDeSocio.EstadoDeAcceso;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-145 (lado identidad) · reenvio, tope diario, estado del acceso y canal del correo. PostgreSQL real, rol del servicio. */
class CU145ReenviarInvitacionDeSocioTest extends BaseDeInvitacionDeSocio {

    @Test
    @DisplayName(
            "E7 · reenviar: el enlace anterior deja de servir; la misma clave no manda otro; quien no es usuario de un"
                    + " socio no recibe nada; quien ya entra tampoco")
    void reenviar() {
        String suCorreo = correoNuevo();
        UUID usuario = usuario(suCorreo);
        UUID ajeno = usuario(correoNuevo());
        invitar(UUID.randomUUID(), suCorreo);
        String viejo = correo.ultimoToken();
        UUID clave = UUID.randomUUID();

        assertThat(reenvio(clave, usuario)).contains(new InvitacionesDeSocio.Invitado(usuario, true, true));
        reenvio(clave, usuario);

        assertThat(correo.enlaces).hasSize(2);
        assertThat(rechazoDeConsultar(viejo)).isNotEqualTo("SIN RECHAZO");
        assertThat(rechazoDeConsultar(correo.ultimoToken())).isEqualTo("SIN RECHAZO");
        assertThat(reenvio(UUID.randomUUID(), ajeno)).isEmpty();
        assertThat(reenvio(UUID.randomUUID(), UUID.randomUUID())).isEmpty();
        totpConfirmado(usuario);
        assertThat(reenvio(UUID.randomUUID(), usuario))
                .contains(new InvitacionesDeSocio.Invitado(usuario, true, false));
        assertThat(correo.enlaces).hasSize(2);
    }

    private Optional<InvitacionesDeSocio.Invitado> reenvio(UUID clave, UUID usuario) {
        return transaccion.execute(e -> socios.reenviar(clave, usuario, comoServicio()));
    }

    @Test
    @DisplayName(
            "E7 · habilitar por id: da el rol y manda el enlace una sola vez; quien ya entra recibe solo el aviso; el"
                    + " personal interno no; quien no existe, tampoco")
    void habilitar() {
        UUID usuario = usuario(correoNuevo());
        UUID clave = UUID.randomUUID();
        assertThat(habilitado(clave, usuario)).contains(new InvitacionesDeSocio.Invitado(usuario, true, true));
        assertThat(habilitado(clave, usuario)).contains(new InvitacionesDeSocio.Invitado(usuario, true, true));
        assertThat(correo.enlaces).hasSize(1);
        assertThat(rolesVivos(usuario)).containsExactly("ANUNCIANTE");
        UUID yaEntra = usuario(correoNuevo());
        totpConfirmado(yaEntra);
        assertThat(habilitado(UUID.randomUUID(), yaEntra))
                .contains(new InvitacionesDeSocio.Invitado(yaEntra, true, false));
        assertThat(rolesVivos(yaEntra)).containsExactly("ANUNCIANTE");
        assertThat(habilitado(UUID.randomUUID(), UUID.randomUUID())).isEmpty();
        UUID interna = usuario(correoNuevo());
        personalInterno(interna);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> habilitado(UUID.randomUUID(), interna))
                .isInstanceOfSatisfying(
                        bo.aportaya.plataforma.dominio.ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU145-07"));
        assertThat(rolesVivos(interna)).doesNotContain("ANUNCIANTE");
        assertThat(correo.enlaces).hasSize(1);
    }

    private Optional<InvitacionesDeSocio.Invitado> habilitado(UUID clave, UUID usuario) {
        return transaccion.execute(e -> socios.habilitar(clave, usuario, comoServicio()));
    }

    @Test
    @DisplayName(
            "E7 · no se le llena el correo a nadie: la sexta invitacion del dia es 422 AP-CU145-15 y la quinta sigue viva")
    void topeDiario() {
        String suCorreo = correoNuevo();
        UUID usuario = usuario(suCorreo);
        for (int i = 0; i < 5; i++) {
            invitar(UUID.randomUUID(), suCorreo);
        }
        assertThat(rechazoDeInvitar(UUID.randomUUID(), suCorreo)).isEqualTo("AP-CU145-15");
        assertThat(correo.enlaces).hasSize(5);
        assertThat(estadosDeTokensDeSocio(usuario))
                .filteredOn("EMITIDO"::equals)
                .hasSize(1);
    }

    @Test
    @DisplayName(
            "E7 · en que esta el acceso: SIN_ACCESO, INVITACION_PENDIENTE, INVITACION_VENCIDA, ACTIVO; el personal interno"
                    + " no se encuentra por correo")
    void estadoDelAcceso() {
        String suCorreo = correoNuevo();
        UUID usuario = usuario(suCorreo);
        assertThat(acceso(suCorreo)).isEqualTo(EstadoDeAcceso.SIN_ACCESO);
        invitar(UUID.randomUUID(), suCorreo);
        assertThat(acceso(suCorreo)).isEqualTo(EstadoDeAcceso.INVITACION_PENDIENTE);
        dsl.execute(
                """
                UPDATE identidad.token_verificacion SET emitido_en = now() - interval '4 days',
                       expira_en = now() - interval '1 day' WHERE usuario_id = ?
                """,
                usuario);
        assertThat(acceso(suCorreo)).isEqualTo(EstadoDeAcceso.INVITACION_VENCIDA);
        totpConfirmado(usuario);
        assertThat(acceso(suCorreo)).isEqualTo(EstadoDeAcceso.ACTIVO);
        revocar(usuario);
        assertThat(acceso(suCorreo)).isEqualTo(EstadoDeAcceso.SIN_ACCESO);
        personalInterno(usuario);
        assertThat(transaccion.<Boolean>execute(
                        e -> personas.buscar(suCorreo, comoServicio()).isPresent()))
                .isFalse();
    }

    private EstadoDeAcceso acceso(String suCorreo) {
        return transaccion.execute(e -> {
            var p = personas.buscar(suCorreo, comoServicio()).orElseThrow();
            assertThat(personas.consultar(List.of(p.usuarioId(), UUID.randomUUID()), comoServicio()))
                    .containsExactly(p);
            return p.acceso();
        });
    }

    @Test
    @DisplayName("Dada una segunda invitacion (otra clave) a la misma persona · Entonces la anterior queda INVALIDADA:"
            + " una sola invitacion viva por persona")
    void reinvitarInvalidaLaAnterior() {
        String correoDeLaPersona = correoNuevo();
        UUID usuario = usuario(correoDeLaPersona);

        invitar(UUID.randomUUID(), correoDeLaPersona);
        invitar(UUID.randomUUID(), correoDeLaPersona);

        assertThat(estadosDeTokensDeSocio(usuario)).containsExactly("INVALIDADO", "EMITIDO");
        assertThat(rolesVivos(usuario)).containsExactly("ANUNCIANTE");
        assertThat(correo.enlaces).hasSize(2);
    }

    // ---- R0 de #639

    @Test
    @DisplayName(
            "R0-H3 · Dada una clave usada con alguien que ya tenia TOTP · Cuando se reusa con otro correo · Entonces"
                    + " 422 AP-CU145-08 y la segunda persona no recibe ANUNCIANTE ni correo")
    void claveTomadaAunqueNoHayaCredencial() {
        String primera = correoNuevo();
        UUID conTotp = usuario(primera);
        totpConfirmado(conTotp);
        String segunda = correoNuevo();
        UUID otra = usuario(segunda);
        UUID clave = UUID.randomUUID();
        assertThat(invitar(clave, primera)).isEqualTo(new InvitacionesDeSocio.Invitado(conTotp, true, false));

        assertThat(rechazoDeInvitar(clave, segunda)).isEqualTo("AP-CU145-08");
        assertThat(rolesVivos(otra)).isEmpty();
        assertThat(correo.enlaces).isEmpty();
        // la misma clave con el mismo correo es el mismo pedido: mismo resultado, sin credencial
        assertThat(invitar(clave, primera)).isEqualTo(new InvitacionesDeSocio.Invitado(conTotp, true, false));
        // la fila que toma la clave nace INVALIDADA: nunca sirve como enlace
        assertThat(estadosDeTokensDeSocio(conTotp)).containsExactly("INVALIDADO");
    }

    @Test
    @DisplayName("R0-H4 · Cuando publicidad invita · Entonces el correo sale por el canal de SOCIO (portal), nunca con"
            + " el texto del backoffice del personal interno")
    void correoPorElCanalDeSocio() {
        String correoDeLaPersona = correoNuevo();
        usuario(correoDeLaPersona);
        invitar(UUID.randomUUID(), correoDeLaPersona);
        assertThat(correo.canales).containsExactly("SOCIO");
    }

    @Test
    @DisplayName("R0-H4 · el asunto y el cuerpo del correo del socio no mencionan el backoffice y llevan el enlace")
    void plantillaDeSocioSinBackoffice() {
        String enlace = PORTAL + "/invitacion#token=abc";
        assertThat(PlantillaCorreoDeInvitacion.asuntoDeSocio())
                .containsIgnoringCase("portal de socios")
                .doesNotContainIgnoringCase("backoffice");
        assertThat(PlantillaCorreoDeInvitacion.htmlDeSocio(enlace, Duration.ofHours(72)))
                .doesNotContainIgnoringCase("backoffice")
                .contains(enlace)
                .contains("72 horas");
    }
}
