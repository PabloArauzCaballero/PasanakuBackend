package bo.aportaya.identidad.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.socios.aplicacion.InvitacionesDeSocio;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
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
        assertThatThrownBy(() -> invitar(UUID.randomUUID(), correoNuevo(), telefono, LocalDate.of(1990, 1, 1)))
                .as("no confirma que ese telefono tiene cuenta")
                .isInstanceOfSatisfying(ErrorDeNegocio.class, e -> {
                    assertThat(e.getMessage()).doesNotContainIgnoringCase("telefono");
                    assertThat(e.detalle()).isEmpty();
                });
    }
}
