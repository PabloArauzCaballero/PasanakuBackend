package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.aplicacion.CU135GobernarRoles;
import bo.aportaya.identidad.aplicacion.CU135GobernarRoles.PedidoDeEdicion;
import bo.aportaya.identidad.infraestructura.RolesPersonalizadosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeAll;

/** Pedir y aprobar un rol, con permisos de cada nivel de riesgo. */
abstract class BaseDeDosPersonas extends BaseDeGobiernoCU08 {

    protected static final String MOTIVO = "Revisado con el area";
    protected static CU135GobernarRoles solicitudes;

    @BeforeAll
    static void armarSolicitudes() {
        solicitudes = new CU135GobernarRoles(
                new Datos(dsl),
                new RolesPersonalizadosRepositorio(),
                accesos,
                DOBLE_DE_STEP_UP,
                Avisos.deIdentidad(),
                Reloj.delSistema());
    }

    protected static UUID pedir(UUID quien, UUID destinatario, UUID rol) {
        return asignar(quien, destinatario, rol).solicitudId().orElseThrow();
    }

    protected static PedidoDeEdicion edicionQueSuma(UUID rol, UUID permiso) {
        Set<String> permisos = new TreeSet<>(accesos.permisosDelRol(semilla, rol));
        permisos.add((String) columna("SELECT codigo FROM identidad.permiso WHERE id = ?", permiso));
        return new PedidoDeEdicion("Rol de prueba", null, permisos, MOTIVO, EVIDENCIA);
    }

    protected static UUID rolDeRiesgo(String riesgo) {
        UUID rol = fixtura.rolGlobal("E13_" + UUID.randomUUID().toString().substring(0, 8));
        fixtura.darPermisoAlRol(rol, permisoDeRiesgo(riesgo));
        return rol;
    }

    protected static UUID permisoDeRiesgo(String riesgo) {
        UUID permiso = fixtura.permiso("E13_" + UUID.randomUUID().toString().substring(0, 12), "prueba", "VER", false);
        semilla.execute("UPDATE identidad.permiso SET nivel_riesgo = ? WHERE id = ?", riesgo, permiso);
        return permiso;
    }

    protected static int asignaciones(UUID usuario) {
        return (Integer) columna(
                "SELECT count(*)::int FROM identidad.asignacion_rol WHERE usuario_id = ? AND revocada_en IS NULL",
                usuario);
    }

    protected static void rechaza(String codigo, ThrowingCallable acto) {
        assertThatThrownBy(acto).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> assertThat(
                        e.codigo().valor())
                .isEqualTo(codigo));
    }
}
