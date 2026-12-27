package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.infraestructura.RolesPersonalizadosRepositorio;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R-SEG-21 · la base rechaza que una persona reuna permisos incompatibles, por cualquier camino, y nunca rechaza quitarlos. */
class CU08SegregacionEnLaBaseTest extends EscriturasDeAccesos {

    @Test
    @DisplayName(
            "Dado quien ejecuta entregas · Cuando se le suma el rol que las autoriza · Entonces la base lo rechaza (R-SEG-21)")
    void segundoRolIncompatible() throws SQLException {
        comoServicio(asignacion(ejecuta));

        assertThatThrownBy(() -> comoServicio(asignacion(autoriza))).hasMessageContaining("R-SEG-21");
        assertThat(asignacionesDe(persona)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un rol que la persona ya tiene · Cuando se le suma al rol el permiso contrario, sin contexto de sesion · Entonces la base lo rechaza")
    void porElCaminoDelRol() throws SQLException {
        UUID vacio = fixtura.rolGlobal("E13_" + UUID.randomUUID().toString().substring(0, 8));
        comoServicio(asignacion(ejecuta));
        comoServicio(asignacion(vacio));

        assertThatThrownBy(() -> ejecutar("", permisoAlRol(vacio, "ENTREGA_AUTORIZAR")))
                .hasMessageContaining("R-SEG-21");
    }

    @Test
    @DisplayName(
            "Dado un rol con un permiso · Cuando se le suma el permiso contrario · Entonces la base lo rechaza aunque nadie lo tenga")
    void elRolSolo() {
        assertThatThrownBy(() -> comoServicio(permisoAlRol(ejecuta, "ENTREGA_AUTORIZAR")))
                .hasMessageContaining("R-SEG-21");
    }

    @Test
    @DisplayName(
            "Dada una asignacion vencida · Cuando se le alarga la vigencia y completa un par · Entonces la base lo rechaza")
    void alargarUnaVencida() throws SQLException {
        comoServicio(asignacion(ejecuta));
        comoServicio(asignacion(autoriza, OffsetDateTime.now().minusMinutes(1)));

        assertThatThrownBy(() -> comoServicio(c -> c.execute(
                        "UPDATE identidad.asignacion_rol SET vigente_hasta = NULL WHERE usuario_id = ? AND rol_id = ?",
                        persona,
                        autoriza)))
                .hasMessageContaining("R-SEG-21");
    }

    @Test
    @DisplayName(
            "Dado quien ya estaba en conflicto · Cuando se le revoca un rol · Entonces se puede: quitar acceso nunca se rechaza")
    void revocarSiempreSePuede() throws SQLException {
        comoServicio(asignacion(ejecuta));
        // El conflicto anterior a la regla: solo el dueno de la base puede fabricarlo, apagando el disparador.
        transaccion.executeWithoutResult(estado -> {
            var dueno = TransaccionesDePrueba.comoDueno(siembra);
            dueno.execute("SET LOCAL session_replication_role = 'replica'");
            asignacion(autoriza).en(dueno);
        });
        assertThat(vivas()).isEqualTo(2);

        comoServicio(c -> c.execute(
                """
                UPDATE identidad.asignacion_rol SET revocada_en = now(), motivo_revocacion = 'regularizacion'
                 WHERE usuario_id = ? AND rol_id = ?
                """,
                persona,
                autoriza));

        assertThat(vivas()).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un control cuyo dueno no ve todas las filas · Cuando se escribe por cualquiera de los dos caminos · Entonces se niega a decidir en vez de aprobar")
    void conDuenioSinVisibilidadFallaCerrado() throws SQLException {
        comoServicio(asignacion(ejecuta));
        UUID vacio = fixtura.rolGlobal("E13_" + UUID.randomUUID().toString().substring(0, 8));

        for (Escritura escritura : List.of(asignacion(autoriza), permisoAlRol(vacio, "ENTREGA_AUTORIZAR"))) {
            assertThatThrownBy(() -> transaccion.executeWithoutResult(estado -> {
                        estado.setRollbackOnly();
                        var dueno = TransaccionesDePrueba.comoDueno(siembra);
                        dueno.execute("CREATE ROLE e13_duenio_comun NOSUPERUSER NOBYPASSRLS");
                        dueno.execute("GRANT USAGE, CREATE ON SCHEMA identidad TO e13_duenio_comun");
                        dueno.execute("GRANT SELECT ON ALL TABLES IN SCHEMA identidad TO e13_duenio_comun");
                        dueno.execute(
                                "ALTER FUNCTION identidad.fn_seg_asignacion_sin_conflicto() OWNER TO e13_duenio_comun");
                        dueno.execute(
                                "ALTER FUNCTION identidad.fn_seg_permiso_de_rol_sin_conflicto() OWNER TO e13_duenio_comun");
                        siembra.execute("SET LOCAL ROLE svc_identidad");
                        siembra.execute("SELECT set_config('app.rol', 'sistema', true)");
                        escritura.en(dsl);
                    }))
                    .hasMessageContaining("BYPASSRLS");
        }
    }

    @Test
    @DisplayName("Dada una transaccion en otro aislamiento · Cuando se asigna un rol · Entonces la base se niega")
    void soloEnReadCommitted() {
        assertThatThrownBy(() -> comoServicio(c -> {
                    c.execute("ROLLBACK");
                    c.execute("BEGIN ISOLATION LEVEL REPEATABLE READ");
                    c.execute("SELECT set_config('app.rol', 'sistema', true)");
                    asignacion(ejecuta).en(c);
                }))
                .hasMessageContaining("READ COMMITTED");
    }

    @Test
    @DisplayName("Dado el servicio · Cuando intenta escribir los pares incompatibles · Entonces no tiene permiso")
    void elServicioNoApagaSuControl() {
        assertThatThrownBy(() -> comoServicio(c -> c.execute("UPDATE identidad.par_incompatible SET motivo = 'x'")))
                .hasMessageContaining("permission denied");
    }

    @Test
    @DisplayName(
            "Dado un rol recien asignado · Cuando se le suma el permiso contrario por el repositorio de roles · Entonces sale AP-CU135-13 y no una falla interna")
    void editarElRolTraduceElRechazo() throws SQLException {
        UUID vacio = fixtura.rolGlobal("E13_" + UUID.randomUUID().toString().substring(0, 8));
        comoServicio(asignacion(ejecuta));
        comoServicio(asignacion(vacio));

        assertThatThrownBy(() -> comoServicio(c ->
                        new RolesPersonalizadosRepositorio().agregarPermisos(c, vacio, List.of("ENTREGA_AUTORIZAR"))))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU135-13"));
    }
}
