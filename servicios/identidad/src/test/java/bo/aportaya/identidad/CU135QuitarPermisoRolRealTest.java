package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.identidad.aplicacion.CU135GobernarRoles;
import bo.aportaya.identidad.aplicacion.CU135GobernarRoles.PedidoDeCreacion;
import bo.aportaya.identidad.aplicacion.CU135GobernarRoles.PedidoDeEdicion;
import bo.aportaya.identidad.aplicacion.CU135GobernarRoles.Resultado;
import bo.aportaya.identidad.infraestructura.RolesPersonalizadosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * D3 (Pablo, 2026-12-08) · CU-135 editar, con el rol de produccion ({@code svc_identidad}) y PostgreSQL real. Cierra
 * {@code ejec2-seguridad-rls} H2.S1.M10: quitarle un permiso a un rol pone FECHA DE FIN ({@code vigente_hasta}) a su
 * fila de {@code rol_permiso}; nunca la borra, y el rol real ya no tiene DELETE sobre esa tabla. Doble declarado
 * (regla 65): el step-up es el de {@link BaseDeGobiernoCU08}.
 */
class CU135QuitarPermisoRolRealTest extends BaseDeGobiernoCU08 {

    private static CU135GobernarRoles casoDeUso;

    @BeforeAll
    static void armar() {
        casoDeUso = new CU135GobernarRoles(
                new Datos(dsl),
                new RolesPersonalizadosRepositorio(),
                accesos,
                DOBLE_DE_STEP_UP,
                Avisos.deIdentidad(),
                Reloj.delSistema());
    }

    private static String sufijo() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase();
    }

    private static String permisoBajo() {
        String codigo = "B08_P_" + sufijo();
        fixtura.permiso(codigo, "tablero", "VER", false);
        return codigo;
    }

    /** Filas del enlace, vigentes o no: la fila NUNCA se borra. */
    private static int filasDelRol(UUID rolId, String codigo) {
        return (Integer) columna(
                """
                SELECT count(*)::int FROM identidad.rol_permiso rp
                  JOIN identidad.permiso p ON p.id = rp.permiso_id
                 WHERE rp.rol_id = ? AND p.codigo = ?
                """,
                rolId,
                codigo);
    }

    /** Filas con la vigencia abierta o por venir: lo que el token todavia puede traer. */
    private static int vigentesDelRol(UUID rolId, String codigo) {
        return (Integer) columna(
                """
                SELECT count(*)::int FROM identidad.rol_permiso rp
                  JOIN identidad.permiso p ON p.id = rp.permiso_id
                 WHERE rp.rol_id = ? AND p.codigo = ?
                   AND (rp.vigente_hasta IS NULL OR rp.vigente_hasta > clock_timestamp())
                """,
                rolId,
                codigo);
    }

    @Test
    @DisplayName(
            "rls: Dado un rol personalizado con dos permisos · Cuando un operador con step-up lo edita dejándole uno,"
                    + " con el rol real del servicio · Entonces el quitado conserva su fila con fecha de fin, el que"
                    + " queda sigue vigente, y queda identidad.rol_editado")
    void quitarUnPermisoPoneFechaDeFin() {
        enTransaccionQueSeDeshace(() -> {
            UUID actor = operador();
            String queda = permisoBajo();
            String sale = permisoBajo();
            Resultado creado = casoDeUso.crear(
                    new PedidoDeCreacion(
                            "B08_" + sufijo(), "Rol de prueba", "descripcion", Set.of(queda, sale), "Alta", EVIDENCIA),
                    como(actor));
            assertThat(creado.estado()).isEqualTo("APLICADO");

            siembra.execute("SET LOCAL ROLE svc_identidad");
            Resultado editado = casoDeUso.editar(
                    creado.rolId(),
                    new PedidoDeEdicion("Rol de prueba", "descripcion", Set.of(queda), "Ya no lo necesita", EVIDENCIA),
                    como(actor));
            siembra.execute("RESET ROLE");

            assertThat(editado.estado()).isEqualTo("APLICADO");
            assertThat(filasDelRol(creado.rolId(), sale))
                    .as("la fila no se borra")
                    .isEqualTo(1);
            assertThat(vigentesDelRol(creado.rolId(), sale))
                    .as("pero ya no rige")
                    .isZero();
            assertThat(vigentesDelRol(creado.rolId(), queda)).isEqualTo(1);
            assertThat(permisosVigentes(creado.rolId())).containsExactly(queda);
            assertThat(eventos("identidad.rol_editado", creado.rolId())).isEqualTo(1);
        });
    }

    @Test
    @DisplayName("rls: limite: volver a dar un permiso quitado REABRE su vigencia, sin una segunda fila")
    void volverADarloReabreLaVigencia() {
        enTransaccionQueSeDeshace(() -> {
            UUID actor = operador();
            String queda = permisoBajo();
            String va = permisoBajo();
            Resultado creado = casoDeUso.crear(
                    new PedidoDeCreacion(
                            "B08_" + sufijo(), "Rol de prueba", "descripcion", Set.of(queda, va), "Alta", EVIDENCIA),
                    como(actor));

            siembra.execute("SET LOCAL ROLE svc_identidad");
            casoDeUso.editar(
                    creado.rolId(),
                    new PedidoDeEdicion("Rol de prueba", "descripcion", Set.of(queda), "Se quita", EVIDENCIA),
                    como(actor));
            assertThat(vigentesDelRol(creado.rolId(), va)).isZero();
            casoDeUso.editar(
                    creado.rolId(),
                    new PedidoDeEdicion("Rol de prueba", "descripcion", Set.of(queda, va), "Se devuelve", EVIDENCIA),
                    como(actor));
            siembra.execute("RESET ROLE");

            assertThat(filasDelRol(creado.rolId(), va)).isEqualTo(1);
            assertThat(vigentesDelRol(creado.rolId(), va)).isEqualTo(1);
        });
    }

    @Test
    @DisplayName(
            "rls: El rol real NO tiene DELETE sobre rol_permiso ni sobre rol, asignacion_rol y permiso, y un DELETE directo es rechazado")
    void elRolRealNoBorraNada() {
        for (String tabla :
                new String[] {"identidad.rol", "identidad.asignacion_rol", "identidad.permiso", "identidad.rol_permiso"
                }) {
            assertThat(siembra.fetchValue("SELECT has_table_privilege('svc_identidad', ?, 'DELETE')", tabla))
                    .as(tabla)
                    .isEqualTo(false);
        }
        assertThat(siembra.fetchValue("SELECT has_table_privilege('svc_identidad', 'identidad.rol_permiso', 'UPDATE')"))
                .isEqualTo(true);
        enTransaccionQueSeDeshace(() -> {
            siembra.execute("SET LOCAL ROLE svc_identidad");
            org.assertj.core.api.Assertions.assertThatThrownBy(
                            () -> siembra.execute("DELETE FROM identidad.rol_permiso WHERE false"))
                    .hasMessageContaining("permission denied");
        });
    }

    @Test
    @DisplayName(
            "rls: limite: los lectores del permiso (permisosDelRol y titularesVigentesDelPermiso) ignoran el permiso con fecha de fin")
    void losLectoresIgnoranLoRevocado() {
        enTransaccionQueSeDeshace(() -> {
            UUID actor = operador();
            String queda = permisoBajo();
            String sale = permisoBajo();
            Resultado creado = casoDeUso.crear(
                    new PedidoDeCreacion(
                            "B08_" + sufijo(), "Rol de prueba", "descripcion", Set.of(queda, sale), "Alta", EVIDENCIA),
                    como(actor));
            UUID titular = fixtura.usuario(TelefonosDePrueba.unico());
            fixtura.asignarRol(titular, creado.rolId(), operador());
            var ahora = java.time.OffsetDateTime.now().plusSeconds(1);
            assertThat(accesos.permisosDelRol(dsl, creado.rolId())).containsExactlyInAnyOrder(queda, sale);
            assertThat(accesos.titularesVigentesDelPermiso(dsl, sale, Set.of(), java.util.Optional.empty(), ahora))
                    .isEqualTo(1);

            siembra.execute("SET LOCAL ROLE svc_identidad");
            casoDeUso.editar(
                    creado.rolId(),
                    new PedidoDeEdicion("Rol de prueba", "descripcion", Set.of(queda), "Se quita", EVIDENCIA),
                    como(actor));
            siembra.execute("RESET ROLE");

            assertThat(accesos.permisosDelRol(dsl, creado.rolId())).containsExactly(queda);
            assertThat(accesos.titularesVigentesDelPermiso(
                            dsl,
                            sale,
                            Set.of(),
                            java.util.Optional.empty(),
                            java.time.OffsetDateTime.now().plusSeconds(1)))
                    .isZero();
        });
    }

    @Test
    @DisplayName(
            "Dado un rol con dos personas que tienen la sesión abierta · Cuando se le quita un permiso · Entonces se cierran las sesiones de esas dos y las de nadie más; y al sumarle uno no se cierra ninguna")
    void quitarCierraLasSesiones() {
        enTransaccionQueSeDeshace(() -> {
            UUID actor = operador();
            String queda = permisoBajo();
            String sale = permisoBajo();
            UUID rol = casoDeUso
                    .crear(
                            new PedidoDeCreacion(
                                    "B08_" + sufijo(),
                                    "Rol de prueba",
                                    "descripcion",
                                    Set.of(queda),
                                    "Alta",
                                    EVIDENCIA),
                            como(actor))
                    .rolId();
            UUID una = conSesion();
            UUID otra = conSesion();
            UUID ajena = conSesion();
            fixtura.asignarRol(una, rol, operador());
            fixtura.asignarRol(otra, rol, operador());

            editar(rol, Set.of(queda, sale), actor);
            assertThat(java.util.List.of(una, otra, ajena)).allMatch(CU135QuitarPermisoRolRealTest::sigueAbierta);

            editar(rol, Set.of(queda), actor);
            assertThat(sigueAbierta(una)).isFalse();
            assertThat(sigueAbierta(otra)).isFalse();
            assertThat(sigueAbierta(ajena)).isTrue();
        });
    }

    private static void editar(UUID rol, Set<String> permisos, UUID actor) {
        siembra.execute("SET LOCAL ROLE svc_identidad");
        casoDeUso.editar(
                rol, new PedidoDeEdicion("Rol de prueba", "descripcion", permisos, "Cambia", EVIDENCIA), como(actor));
        siembra.execute("RESET ROLE");
    }

    private static UUID conSesion() {
        UUID usuario = operador();
        siembra.execute(
                """
                INSERT INTO identidad.sesion
                    (id, usuario_id, dispositivo_id, iniciada_en, ultima_actividad_en, expira_en, ip_origen)
                VALUES (gen_random_uuid(), ?, ?, now(), now(), now() + interval '1 hour', '127.0.0.1'::inet)
                """,
                usuario,
                fixtura.dispositivoConfiable(usuario, "huella-" + usuario));
        return usuario;
    }

    private static boolean sigueAbierta(UUID usuario) {
        return (Boolean)
                columna("SELECT bool_and(revocada_en IS NULL) FROM identidad.sesion WHERE usuario_id = ?", usuario);
    }

    private static java.util.List<String> permisosVigentes(UUID rolId) {
        return siembra.fetch(
                        """
                SELECT p.codigo FROM identidad.rol_permiso rp JOIN identidad.permiso p ON p.id = rp.permiso_id
                 WHERE rp.rol_id = ? AND (rp.vigente_hasta IS NULL OR rp.vigente_hasta > clock_timestamp())
                """,
                        rolId)
                .getValues(0, String.class);
    }
}
