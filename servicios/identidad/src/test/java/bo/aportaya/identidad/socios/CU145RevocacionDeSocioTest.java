package bo.aportaya.identidad.socios;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** MKT Ola 2 · CU-145 (lado identidad): publicidad revoca el acceso del usuario del socio (L3.H1.M3). */
class CU145RevocacionDeSocioTest extends BaseDeInvitacionDeSocio {

    @Test
    @DisplayName("Dado un usuario del socio con ANUNCIANTE y una sesion abierta · Cuando publicidad revoca · Entonces"
            + " pierde ANUNCIANTE, su sesion se cierra y la invitacion sin usar deja de servir")
    void revocaRolSesionesEInvitacion() {
        String correoDeLaPersona = correoNuevo();
        UUID usuario = usuario(correoDeLaPersona);
        invitar(UUID.randomUUID(), correoDeLaPersona);
        String token = correo.ultimoToken();
        // R-SEG-10: con ANUNCIANTE (rol operativo) la base no abre sesion sin TOTP confirmado.
        totpConfirmado(usuario);
        sesionAbierta(usuario);

        assertThat(revocar(usuario)).isTrue();

        assertThat(rolesVivos(usuario)).isEmpty();
        assertThat(sesionesVivas(usuario)).isZero();
        assertThat(estadosDeTokensDeSocio(usuario)).containsExactly("INVALIDADO");
        assertThat(rechazoDeConsultar(token)).isEqualTo("AP-CU09-04");
    }

    @Test
    @DisplayName("Dado un participante que tambien tiene otro rol · Cuando se revoca su acceso de socio · Entonces"
            + " conserva la cuenta y sus otros roles")
    void conservaOtrosRoles() {
        String correoDeLaPersona = correoNuevo();
        UUID usuario = usuario(correoDeLaPersona);
        UUID rolPropio = UUID.randomUUID();
        dsl.execute(
                "INSERT INTO identidad.rol (id, codigo, nombre, ambito, es_sistema) VALUES (?, ?, 'Otro', 'GLOBAL', false)",
                rolPropio,
                "OTRO" + UUID.randomUUID().toString().substring(0, 8));
        dsl.execute(
                """
                INSERT INTO identidad.asignacion_rol (id, usuario_id, rol_id, ambito, otorgada_por, otorgada_en)
                VALUES (gen_random_uuid(), ?, ?, 'GLOBAL', ?, now())
                """,
                usuario,
                rolPropio,
                servicio);
        invitar(UUID.randomUUID(), correoDeLaPersona);

        revocar(usuario);

        assertThat(rolesVivos(usuario)).hasSize(1).doesNotContain("ANUNCIANTE");
        assertThat(dsl.fetchCount(
                        org.jooq.impl.DSL.table("identidad.usuario"),
                        org.jooq.impl.DSL.field("id").eq(usuario)))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("Dado un acceso ya revocado · Cuando publicidad revoca otra vez · Entonces no falla (204) y no cambia"
            + " nada")
    void idempotente() {
        String correoDeLaPersona = correoNuevo();
        UUID usuario = usuario(correoDeLaPersona);
        invitar(UUID.randomUUID(), correoDeLaPersona);
        revocar(usuario);
        var revocadaEn = dsl.fetchOne(
                        "SELECT max(revocada_en) FROM identidad.asignacion_rol WHERE usuario_id = ?", usuario)
                .get(0);

        assertThat(revocar(usuario)).isTrue();

        assertThat(dsl.fetchOne("SELECT max(revocada_en) FROM identidad.asignacion_rol WHERE usuario_id = ?", usuario)
                        .get(0))
                .isEqualTo(revocadaEn);
        assertThat(rolesVivos(usuario)).isEmpty();
    }

    @Test
    @DisplayName("Dado un usuario que no existe · Cuando publicidad revoca · Entonces 404 (false) sin escribir nada")
    void inexistente() {
        assertThat(revocar(UUID.randomUUID())).isFalse();
    }
}
