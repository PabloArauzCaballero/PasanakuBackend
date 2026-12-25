package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.identidad.aplicacion.CU135GobernarRoles.PedidoDeEdicion;
import bo.aportaya.identidad.aplicacion.GobiernoDeAccesos.PedidoDeAsignacion;
import bo.aportaya.identidad.web.generado.modelo.EntradaAltaUsuarioInterno;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

/** ADR-095 · la segunda persona es de verdad otra, y lo que aprueba es lo que se pidio. */
class CU08SegundaPersonaTest extends BaseDeDosPersonas {

    @Test
    @DisplayName("Dado quien tiene un rol · Cuando propone o aprueba sumarle un permiso · Entonces se rechaza")
    void elTitularNoDecideSobreSuRol() {
        enTransaccionQueSeDeshace(() -> {
            UUID titular = operador();
            UUID rol = rolDeRiesgo("MEDIO");
            fixtura.asignarRol(titular, rol, operador());
            var edicion = edicionQueSuma(rol, permisoDeRiesgo("CRITICO"));

            rechaza("AP-CU135-17", () -> solicitudes.editar(rol, edicion, como(titular)));
            UUID solicitud = solicitudes.editar(rol, edicion, como(operador())).solicitudId();
            rechaza("AP-CU135-17", () -> solicitudes.aprobar(solicitud, MOTIVO, EVIDENCIA, como(titular)));
        });
    }

    @Test
    @DisplayName(
            "Dado un pedido sin vencimiento · Cuando se pide lo mismo con otro plazo · Entonces se rechaza avisando")
    void otroPlazoNoEsElMismoPedido() {
        enTransaccionQueSeDeshace(() -> {
            UUID quien = operador();
            UUID destinatario = operador();
            UUID rol = rolDeRiesgo("ALTO");
            pedir(quien, destinatario, rol);

            rechaza(
                    "AP-CU135-16",
                    () -> gobierno.asignar(
                            new PedidoDeAsignacion(
                                    destinatario,
                                    rol,
                                    "GLOBAL",
                                    Optional.empty(),
                                    Optional.of(OffsetDateTime.now().plusDays(1)),
                                    "Cobertura de funciones aprobada",
                                    EVIDENCIA),
                            como(quien)));
        });
    }

    @Test
    @DisplayName(
            "Dado un pedido · Cuando quien lo hizo fue suspendido, o pasaron siete dias · Entonces no se puede aprobar")
    void pedidoSinSosten() {
        enTransaccionQueSeDeshace(() -> {
            UUID quien = operador();
            UUID deSuspendido = pedir(quien, operador(), rolDeRiesgo("ALTO"));
            semilla.execute("UPDATE identidad.usuario SET estado = 'SUSPENDIDO' WHERE id = ?", quien);
            rechaza("AP-CU135-15", () -> solicitudes.aprobar(deSuspendido, MOTIVO, EVIDENCIA, como(operador())));

            UUID viejo = pedir(operador(), operador(), rolDeRiesgo("ALTO"));
            semilla.execute(
                    "UPDATE identidad.solicitud_cambio_rol SET propuesta_en = now() - interval '8 days' WHERE id = ?",
                    viejo);
            rechaza("AP-CU135-15", () -> solicitudes.aprobar(viejo, MOTIVO, EVIDENCIA, como(operador())));
        });
    }

    @Test
    @DisplayName(
            "Dado un aprobador que debe su acceso solo a quien pide · Cuando aprueba · Entonces se rechaza, hasta que un tercero lo confirme")
    void elAprobadorSinConfirmar() {
        enTransaccionQueSeDeshace(() -> {
            UUID quien = operador();
            UUID nuevo = operador();
            fixtura.asignarRol(nuevo, rolDeRiesgo("ALTO"), quien);
            UUID solicitud = pedir(quien, operador(), rolDeRiesgo("CRITICO"));
            rechaza("AP-CU135-18", () -> solicitudes.aprobar(solicitud, MOTIVO, EVIDENCIA, como(nuevo)));

            UUID tercero = operador();
            solicitudes.aprobar(pedir(quien, nuevo, rolDeRiesgo("ALTO")), MOTIVO, EVIDENCIA, como(tercero));
            assertThat(solicitudes
                            .aprobar(solicitud, MOTIVO, EVIDENCIA, como(nuevo))
                            .estado())
                    .isEqualTo("APLICADO");
        });
    }

    @Test
    @DisplayName(
            "Dada un alta con un rol de riesgo alto · Cuando la hace una sola persona · Entonces la cuenta nace sin rol y el rol queda pedido")
    void elAltaNaceSinElRol() {
        enTransaccionQueSeDeshace(() -> {
            UUID rol = rolDeRiesgo("CRITICO");

            var detalle = gestion.crear(alta(codigoDe(rol)), como(operador()));

            assertThat(detalle.getRoles()).isEmpty();
            assertThat(asignaciones(detalle.getUsuarioId())).isZero();
            UUID solicitud = (UUID) columna(
                    "SELECT id FROM identidad.solicitud_cambio_rol WHERE rol_id = ? AND estado = 'PENDIENTE'", rol);
            solicitudes.aprobar(solicitud, MOTIVO, EVIDENCIA, como(operador()));
            assertThat(asignaciones(detalle.getUsuarioId())).isEqualTo(1);
        });
    }

    @Test
    @DisplayName(
            "Dada un alta con un rol que no es de personal interno · Cuando se pide · Entonces se rechaza sin crear nada")
    void elAltaRespetaLaListaBlanca() {
        enTransaccionQueSeDeshace(() -> {
            rolLlamado("SERVICIO_ENTREGAS");
            var entrada = alta("SERVICIO_ENTREGAS");

            org.assertj.core.api.Assertions.assertThatThrownBy(() -> gestion.crear(entrada, como(operador())))
                    .isInstanceOf(AccessDeniedException.class);
            assertThat(columna("SELECT count(*)::int FROM identidad.usuario WHERE correo = ?", entrada.getCorreo()))
                    .isEqualTo(0);
        });
    }

    private static PedidoDeEdicion edicionQueSuma(UUID rol, UUID permiso) {
        Set<String> permisos = new java.util.TreeSet<>(accesos.permisosDelRol(semilla, rol));
        permisos.add((String) columna("SELECT codigo FROM identidad.permiso WHERE id = ?", permiso));
        return new PedidoDeEdicion("Rol de prueba", null, permisos, MOTIVO, EVIDENCIA);
    }

    private static String codigoDe(UUID rol) {
        return (String) columna("SELECT codigo FROM identidad.rol WHERE id = ?", rol);
    }

    private static EntradaAltaUsuarioInterno alta(String rolCodigo) {
        return new EntradaAltaUsuarioInterno()
                .nombres("Sintetica")
                .apellidos("Prueba")
                .correo("alta." + UUID.randomUUID() + "@correo.example")
                .telefono("+59175" + ThreadLocalRandom.current().nextInt(100_000, 1_000_000))
                .fechaNacimiento(LocalDate.of(1990, 1, 1))
                .departamento("SISTEMAS")
                .cargo("Analista de prueba")
                .rolCodigo(rolCodigo)
                .motivo("Alta de prueba con su rol")
                .evidenciaMfa(EVIDENCIA);
    }
}
