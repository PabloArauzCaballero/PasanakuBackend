package bo.aportaya.identidad.socios;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.identidad.infraestructura.PlantillaCorreoDeInvitacion;
import bo.aportaya.identidad.socios.aplicacion.InvitacionesDeSocio;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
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
        assertThat(correo.enlaces.get(0)).startsWith(PORTAL + "/acceso/invitacion#token=");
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
        List<CompletableFuture<InvitacionesDeSocio.Resultado>> pedidos = new ArrayList<>();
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
    }

    @Test
    @DisplayName(
            "Dado un correo sin cuenta · Cuando publicidad lo invita · Entonces no se escribe nada"
                    + " (CuentaNuevaPendiente, DECISION_REQUIRED L3-A7: la base exige telefono y fecha que el contrato no trae)")
    void correoSinCuentaNoEscribeNada() {
        long antes = dsl.fetchCount(org.jooq.impl.DSL.table("identidad.usuario"));

        var resultado = invitar(UUID.randomUUID(), correoNuevo());

        assertThat(resultado).isInstanceOf(InvitacionesDeSocio.CuentaNuevaPendiente.class);
        assertThat(dsl.fetchCount(org.jooq.impl.DSL.table("identidad.usuario"))).isEqualTo(antes);
        assertThat(correo.enlaces).isEmpty();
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
        String enlace = PORTAL + "/acceso/invitacion#token=abc";
        assertThat(PlantillaCorreoDeInvitacion.asuntoDeSocio())
                .containsIgnoringCase("portal de socios")
                .doesNotContainIgnoringCase("backoffice");
        assertThat(PlantillaCorreoDeInvitacion.htmlDeSocio(enlace, Duration.ofHours(72)))
                .doesNotContainIgnoringCase("backoffice")
                .contains(enlace)
                .contains("72 horas");
    }
}
