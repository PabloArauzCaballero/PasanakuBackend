package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.aplicacion.CU135GobernarRoles;
import bo.aportaya.identidad.aplicacion.GobiernoDeAccesos.ResultadoDeAsignacion;
import bo.aportaya.identidad.infraestructura.RolesPersonalizadosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** ADR-095 · dar un rol con un permiso ALTO o CRITICO necesita a dos personas, y ninguna es quien lo recibe. */
class CU08DosPersonasTest extends BaseDeGobiernoCU08 {

    private static final String MOTIVO = "Revisado con el area";
    private static CU135GobernarRoles solicitudes;

    @BeforeAll
    static void armarSolicitudes() {
        solicitudes = new CU135GobernarRoles(
                new Datos(dsl),
                new RolesPersonalizadosRepositorio(),
                accesos,
                DOBLE_DE_STEP_UP,
                new Outbox("identidad"),
                Reloj.delSistema());
    }

    @ParameterizedTest
    @ValueSource(strings = {"ALTO", "CRITICO"})
    @DisplayName("Dado un rol de riesgo alto · Cuando una persona lo asigna · Entonces queda pedido y nadie lo recibe")
    void unaSolaPersonaNoAlcanza(String riesgo) {
        enTransaccionQueSeDeshace(() -> {
            UUID destinatario = operador();
            UUID rol = rolDeRiesgo(riesgo);

            ResultadoDeAsignacion primera = asignar(operador(), destinatario, rol);
            ResultadoDeAsignacion repetida = asignar(operador(), destinatario, rol);

            assertThat(primera.solicitudId()).isPresent();
            assertThat(primera.asignacionId()).isNull();
            assertThat(repetida.solicitudId()).as("pedir lo mismo no duplica").isEqualTo(primera.solicitudId());
            assertThat(asignaciones(destinatario)).isZero();
            assertThat(eventos("identidad.aviso_de_acceso_solicitado", destinatario))
                    .as("al destinatario todavia no se le aviso nada")
                    .isZero();
        });
    }

    @Test
    @DisplayName("Dado un rol sin permisos altos · Cuando una persona lo asigna · Entonces se da en el acto")
    void elRiesgoBajoSigueIgual() {
        enTransaccionQueSeDeshace(() -> {
            UUID destinatario = operador();

            ResultadoDeAsignacion r = asignar(operador(), destinatario, rolDeRiesgo("MEDIO"));

            assertThat(r.solicitudId()).isEmpty();
            assertThat(asignaciones(destinatario)).isEqualTo(1);
        });
    }

    @Test
    @DisplayName(
            "Dado un rol pedido · Cuando otra persona lo aprueba · Entonces se asigna a nombre de quien aprobo, una sola vez")
    void laSegundaPersonaLoDa() {
        enTransaccionQueSeDeshace(() -> {
            UUID aprobador = operador();
            UUID destinatario = operador();
            UUID solicitud = pedir(operador(), destinatario, rolDeRiesgo("CRITICO"));

            solicitudes.aprobar(solicitud, MOTIVO, EVIDENCIA, como(aprobador));

            assertThat(asignaciones(destinatario)).isEqualTo(1);
            assertThat(columna("SELECT otorgada_por FROM identidad.asignacion_rol WHERE usuario_id = ?", destinatario))
                    .isEqualTo(aprobador);
            assertThat(eventos("identidad.aviso_de_acceso_solicitado", destinatario))
                    .isEqualTo(1);
            rechaza("AP-CU135-14", () -> solicitudes.aprobar(solicitud, MOTIVO, EVIDENCIA, como(operador())));
        });
    }

    @Test
    @DisplayName(
            "Dado un rol pedido · Cuando lo aprueba quien lo pidio o quien lo recibiria · Entonces se rechaza y no se asigna")
    void niQuienPideNiQuienRecibe() {
        enTransaccionQueSeDeshace(() -> {
            UUID quienPide = operador();
            UUID destinatario = operador();
            UUID solicitud = pedir(quienPide, destinatario, rolDeRiesgo("ALTO"));

            rechaza("AP-CU135-12", () -> solicitudes.aprobar(solicitud, MOTIVO, EVIDENCIA, como(quienPide)));
            assertThat(asignaciones(destinatario)).isZero();
            rechaza("AP-CU08-04", () -> solicitudes.aprobar(solicitud, MOTIVO, EVIDENCIA, como(destinatario)));
            assertThat(asignaciones(destinatario)).isZero();
        });
    }

    @Test
    @DisplayName(
            "Dado un rol pedido · Cuando cambian sus permisos antes de aprobarlo · Entonces la aprobacion se rechaza: no es lo que se vio")
    void elRolCambioEnElMedio() {
        enTransaccionQueSeDeshace(() -> {
            UUID destinatario = operador();
            UUID rol = rolDeRiesgo("ALTO");
            UUID solicitud = pedir(operador(), destinatario, rol);
            fixtura.darPermisoAlRol(rol, permisoDeRiesgo("CRITICO"));

            rechaza("AP-CU135-15", () -> solicitudes.aprobar(solicitud, MOTIVO, EVIDENCIA, como(operador())));
            assertThat(asignaciones(destinatario)).isZero();
        });
    }

    @Test
    @DisplayName("Dado un rol pedido · Cuando otra persona lo rechaza · Entonces nadie lo recibe y no se puede aprobar")
    void rechazado() {
        enTransaccionQueSeDeshace(() -> {
            UUID destinatario = operador();
            UUID solicitud = pedir(operador(), destinatario, rolDeRiesgo("ALTO"));

            solicitudes.rechazar(solicitud, MOTIVO, EVIDENCIA, como(operador()));

            assertThat(asignaciones(destinatario)).isZero();
            rechaza("AP-CU135-14", () -> solicitudes.aprobar(solicitud, MOTIVO, EVIDENCIA, como(operador())));
        });
    }

    private static UUID pedir(UUID quien, UUID destinatario, UUID rol) {
        return asignar(quien, destinatario, rol).solicitudId().orElseThrow();
    }

    private static UUID rolDeRiesgo(String riesgo) {
        UUID rol = fixtura.rolGlobal("E13_" + UUID.randomUUID().toString().substring(0, 8));
        fixtura.darPermisoAlRol(rol, permisoDeRiesgo(riesgo));
        return rol;
    }

    private static UUID permisoDeRiesgo(String riesgo) {
        UUID permiso = fixtura.permiso("E13_" + UUID.randomUUID().toString().substring(0, 12), "prueba", "VER", false);
        semilla.execute("UPDATE identidad.permiso SET nivel_riesgo = ? WHERE id = ?", riesgo, permiso);
        return permiso;
    }

    private static int asignaciones(UUID usuario) {
        return (Integer) columna(
                "SELECT count(*)::int FROM identidad.asignacion_rol WHERE usuario_id = ? AND revocada_en IS NULL",
                usuario);
    }

    private static void rechaza(String codigo, ThrowingCallable acto) {
        assertThatThrownBy(acto).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> assertThat(
                        e.codigo().valor())
                .isEqualTo(codigo));
    }
}
