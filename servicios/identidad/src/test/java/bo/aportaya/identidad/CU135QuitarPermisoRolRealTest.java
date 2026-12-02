package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.identidad.aplicacion.CU135GobernarRoles;
import bo.aportaya.identidad.aplicacion.CU135GobernarRoles.PedidoDeCreacion;
import bo.aportaya.identidad.aplicacion.CU135GobernarRoles.PedidoDeEdicion;
import bo.aportaya.identidad.aplicacion.CU135GobernarRoles.Resultado;
import bo.aportaya.identidad.infraestructura.RolesPersonalizadosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * B-08 · CU-135 editar, con el rol de produccion ({@code svc_identidad}).
 *
 * <p>Quitarle un permiso a un rol es un {@code DELETE} sobre {@code rol_permiso}, la tabla de enlace. Las demas
 * pruebas de CU-135 corren como el dueño de la base; con el rol real, sin el permiso de borrado, ningun rol podia
 * perder un permiso. Doble declarado (regla 65): el step-up es el de {@link BaseDeGobiernoCU08}.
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
                new Outbox("identidad"),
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

    private static int permisosDelRol(UUID rolId, String codigo) {
        return (Integer) columna(
                """
                SELECT count(*)::int FROM identidad.rol_permiso rp
                  JOIN identidad.permiso p ON p.id = rp.permiso_id
                 WHERE rp.rol_id = ? AND p.codigo = ?
                """,
                rolId,
                codigo);
    }

    @Test
    @DisplayName(
            "rls: Dado un rol personalizado con dos permisos de riesgo bajo · Cuando un operador con step-up lo edita"
                    + " dejándole uno, con el rol real del servicio · Entonces el permiso quitado ya no está en"
                    + " rol_permiso, el que queda sigue, y queda identidad.rol_editado")
    void quitaUnPermisoConElRolReal() {
        enTransaccionQueSeDeshace(() -> {
            UUID actor = operador();
            String queda = permisoBajo();
            String sale = permisoBajo();
            Resultado creado = casoDeUso.crear(
                    new PedidoDeCreacion(
                            "B08_" + sufijo(), "Rol de prueba", "descripcion", Set.of(queda, sale), "Alta", EVIDENCIA),
                    como(actor));
            assertThat(creado.estado()).isEqualTo("APLICADO");

            dsl.execute("SET LOCAL ROLE svc_identidad");
            Resultado editado = casoDeUso.editar(
                    creado.rolId(),
                    new PedidoDeEdicion("Rol de prueba", "descripcion", Set.of(queda), "Ya no lo necesita", EVIDENCIA),
                    como(actor));
            dsl.execute("RESET ROLE");

            assertThat(editado.estado()).isEqualTo("APLICADO");
            assertThat(permisosDelRol(creado.rolId(), sale)).isZero();
            assertThat(permisosDelRol(creado.rolId(), queda)).isEqualTo(1);
            assertThat(eventos("identidad.rol_editado", creado.rolId())).isEqualTo(1);
        });
    }

    @Test
    @DisplayName("rls: El rol real sigue sin poder borrar un rol ni una asignación: el permiso es solo sobre el enlace")
    void elRolRealNoBorraRolesNiAsignaciones() {
        for (String tabla : new String[] {"identidad.rol", "identidad.asignacion_rol", "identidad.permiso"}) {
            assertThat(dsl.fetchValue(
                            "SELECT has_table_privilege('svc_identidad', ?, 'DELETE')", tabla))
                    .as(tabla)
                    .isEqualTo(false);
        }
        assertThat(dsl.fetchValue("SELECT has_table_privilege('svc_identidad', 'identidad.rol_permiso', 'DELETE')"))
                .isEqualTo(true);
    }
}
