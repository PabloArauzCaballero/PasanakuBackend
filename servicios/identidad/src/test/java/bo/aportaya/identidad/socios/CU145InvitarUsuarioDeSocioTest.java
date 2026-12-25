package bo.aportaya.identidad.socios;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.identidad.infraestructura.PlantillaCorreoDeInvitacion;
import bo.aportaya.identidad.socios.aplicacion.InvitacionesDeSocio;
import bo.aportaya.identidad.socios.dominio.PersonaDeSocio.EstadoDeAcceso;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** MKT Ola 2 · CU-145 (lado identidad): invitar al usuario del socio, contra PostgreSQL real (L3.H1.M1). */
class CU145InvitarUsuarioDeSocioTest extends BaseDeInvitacionDeSocio {

    @Test
    @DisplayName(
            "Dado un participante con correo · Cuando publicidad lo invita · Entonces recibe ANUNCIANTE y UN correo"
                    + " con el enlace al portal de socios y el token en el fragmento, guardado solo como hash")
    void invitaYMandaUnCorreoAlPortal() {
        String correoDeLaPersona = correoNuevo();
        UUID usuario = usuario(correoDeLaPersona);

        var resultado = invitar(UUID.randomUUID(), correoDeLaPersona.toUpperCase(java.util.Locale.ROOT));

        assertThat(resultado).isEqualTo(new InvitacionesDeSocio.Invitado(usuario, true, true));
        assertThat(rolesVivos(usuario)).containsExactly("ANUNCIANTE");
        assertThat(correo.enlaces).hasSize(1);
        assertThat(correo.enlaces.get(0)).startsWith(PORTAL + "/invitacion#token=");
        assertThat(correo.enlaces.get(0)).doesNotContain("?");
        String token = correo.ultimoToken();
        assertThat(estadosDeTokensDeSocio(usuario)).containsExactly("EMITIDO");
        assertThat(dsl.fetchCount(
                        org.jooq.impl.DSL.table("identidad.token_verificacion"),
                        org.jooq.impl.DSL.field("hash_token").eq(token)))
                .as("el valor plano del token no se guarda (regla 90.2.9)")
                .isZero();
        assertThat(dsl.fetchOne(
                                """
                                SELECT extract(epoch FROM expira_en - emitido_en)::int FROM identidad.token_verificacion
                                WHERE usuario_id = ? AND proposito = 'INVITACION_SOCIO'
                                """,
                                usuario)
                        .get(0, Integer.class))
                .as("vence a las 72 h de la politica sembrada")
                .isEqualTo(72 * 3600);
    }

    @Test
    @DisplayName(
            "Dada la misma Idempotency-Key · Cuando publicidad repite el pedido · Entonces devuelve el mismo usuario,"
                    + " no duplica el rol y NO manda otro correo")
    void mismaClaveMismoUsuarioUnSoloCorreo() {
        String correoDeLaPersona = correoNuevo();
        UUID usuario = usuario(correoDeLaPersona);
        UUID clave = UUID.randomUUID();

        var primera = invitar(clave, correoDeLaPersona);
        var segunda = invitar(clave, correoDeLaPersona);

        assertThat(segunda).isEqualTo(primera);
        assertThat(correo.enlaces).hasSize(1);
        assertThat(rolesVivos(usuario)).containsExactly("ANUNCIANTE");
        assertThat(estadosDeTokensDeSocio(usuario)).containsExactly("EMITIDO");
    }

    @Test
    @DisplayName("Dados dos pedidos SIMULTANEOS con la misma clave · Entonces hay un solo token, un solo rol y un solo"
            + " correo (el candado sobre la clave ordena la carrera)")
    void mismaClaveEnParaleloUnSoloEfecto() throws Exception {
        String correoDeLaPersona = correoNuevo();
        UUID usuario = usuario(correoDeLaPersona);
        UUID clave = UUID.randomUUID();
        var largada = new CountDownLatch(1);
        List<CompletableFuture<InvitacionesDeSocio.Invitado>> pedidos = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            pedidos.add(CompletableFuture.supplyAsync(() -> {
                try {
                    largada.await();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(e);
                }
                return invitar(clave, correoDeLaPersona);
            }));
        }
        largada.countDown();

        assertThat(pedidos.get(0).get()).isEqualTo(pedidos.get(1).get());
        assertThat(correo.enlaces).hasSize(1);
        assertThat(rolesVivos(usuario)).containsExactly("ANUNCIANTE");
        assertThat(estadosDeTokensDeSocio(usuario)).hasSize(1);
    }

    @Test
    @DisplayName("Dado el correo de una persona del equipo interno · Cuando publicidad la invita · Entonces 422"
            + " AP-CU145-07, sin rol, sin token y sin correo")
    void personalInternoNo() {
        String correoDeLaPersona = correoNuevo();
        UUID operador = usuario(correoDeLaPersona);
        personalInterno(operador);

        assertThat(rechazoDeInvitar(UUID.randomUUID(), correoDeLaPersona)).isEqualTo("AP-CU145-07");
        assertThat(rolesVivos(operador)).isEmpty();
        assertThat(estadosDeTokensDeSocio(operador)).isEmpty();
        assertThat(correo.enlaces).isEmpty();
    }

    @Test
    @DisplayName("Dada una clave ya usada para invitar a otra persona · Cuando se reusa con otro correo · Entonces 422"
            + " AP-CU145-08 y no se escribe nada para la segunda persona")
    void claveDeOtraInvitacion() {
        String primera = correoNuevo();
        usuario(primera);
        String segunda = correoNuevo();
        UUID otra = usuario(segunda);
        UUID clave = UUID.randomUUID();
        invitar(clave, primera);

        assertThat(rechazoDeInvitar(clave, segunda)).isEqualTo("AP-CU145-08");
        assertThat(rolesVivos(otra)).isEmpty();
        assertThat(correo.enlaces).hasSize(1);
    }

    @Test
    @DisplayName("Dado un participante que ya tiene TOTP confirmado · Cuando publicidad lo invita · Entonces recibe"
            + " ANUNCIANTE y no se le manda credencial nueva (invitacionEnviada = false)")
    void conTotpConfirmadoNoMandaCredencial() {
        String correoDeLaPersona = correoNuevo();
        UUID usuario = usuario(correoDeLaPersona);
        totpConfirmado(usuario);

        var resultado = invitar(UUID.randomUUID(), correoDeLaPersona);

        assertThat(resultado).isEqualTo(new InvitacionesDeSocio.Invitado(usuario, true, false));
        assertThat(rolesVivos(usuario)).containsExactly("ANUNCIANTE");
        assertThat(correo.enlaces).isEmpty();
        assertThat(correo.avisos)
                .as("E7: se entera de que ya puede entrar")
                .containsExactly(correoDeLaPersona + " " + PORTAL);
    }

    @Test
    @DisplayName(
            "Dado un correo sin cuenta · Cuando publicidad lo invita sin telefono o sin fecha de nacimiento, o con un"
                    + " menor · Entonces 422 AP-CU145-09 y no se escribe nada")
    void correoSinCuentaNoEscribeNada() {
        long antes = dsl.fetchCount(org.jooq.impl.DSL.table("identidad.usuario"));

        assertThat(rechazoDeInvitar(UUID.randomUUID(), correoNuevo())).isEqualTo("AP-CU145-09");
        assertThat(rechazo(correoNuevo(), "+59171234567", null)).isEqualTo("AP-CU145-09");
        assertThat(rechazo(correoNuevo(), null, LocalDate.of(1990, 1, 1))).isEqualTo("AP-CU145-09");
        assertThat(rechazo(correoNuevo(), "+59171234567", LocalDate.now().minusYears(17)))
                .isEqualTo("AP-CU145-09");

        assertThat(dsl.fetchCount(org.jooq.impl.DSL.table("identidad.usuario"))).isEqualTo(antes);
        assertThat(correo.enlaces).isEmpty();
    }

    private String rechazo(String correoDeLaPersona, String telefono, LocalDate nacimiento) {
        try {
            invitar(UUID.randomUUID(), correoDeLaPersona, telefono, nacimiento);
            return "SIN RECHAZO";
        } catch (ErrorDeNegocio e) {
            return e.codigo().valor();
        }
    }

    private static String telefonoNuevo() {
        return "+5916" + ThreadLocalRandom.current().nextInt(1_000_000, 10_000_000);
    }

    @Test
    @DisplayName(
            "E7 · Dado un correo sin cuenta con telefono y nacimiento · Entonces abre la cuenta en PRE_REGISTRO, le da"
                    + " ANUNCIANTE y manda UN enlace; la misma clave no abre otra; un telefono ajeno es 422 AP-CU145-10")
    void cuentaNueva() {
        String nuevo = correoNuevo();
        String telefono = telefonoNuevo();
        UUID clave = UUID.randomUUID();

        var primera = invitar(clave, nuevo, telefono, LocalDate.of(1990, 1, 1));
        var segunda = invitar(clave, nuevo, telefono, LocalDate.of(1990, 1, 1));

        assertThat(primera.yaExistia()).isFalse();
        assertThat(primera.invitacionEnviada()).isTrue();
        assertThat(segunda.usuarioId()).isEqualTo(primera.usuarioId());
        assertThat(correo.enlaces).hasSize(1);
        assertThat(rolesVivos(primera.usuarioId())).containsExactly("ANUNCIANTE");
        assertThat(dsl.fetchOne(
                                "SELECT estado || '/' || nivel_kyc || '/' || nombres || '/' || apellidos FROM identidad.usuario WHERE id = ?",
                                primera.usuarioId())
                        .get(0, String.class))
                .isEqualTo("PRE_REGISTRO/NINGUNO/Ana/Prueba");
        assertThat(rechazo(correoNuevo(), telefono, LocalDate.of(1990, 1, 1))).isEqualTo("AP-CU145-10");
    }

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
