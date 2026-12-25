package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.identidad.aplicacion.SolicitudPendiente;
import bo.aportaya.identidad.aplicacion.SolicitudPendiente.Persona;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.pruebas.Espera;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** ADR-095 · quien aprueba ve a todas las personas que recibirian un permiso, y aprueba para esas y ninguna mas. */
class CU135QuienesRecibenTest extends BaseDeDosPersonas {

    private static final List<UUID> ROLES_CONFIRMADOS = new ArrayList<>();

    @Test
    @DisplayName(
            "Dado un rol con una persona · Cuando se pide sumarle un permiso critico · Entonces el pedido dice quien lo pide, quien lo recibe y cual es")
    void elPedidoDiceQuienesReciben() {
        enTransaccionQueSeDeshace(() -> {
            UUID quien = operador();
            UUID titular = operador();
            UUID rol = rolDeRiesgo("MEDIO");
            fixtura.asignarRol(titular, rol, operador());
            UUID critico = permisoDeRiesgo("CRITICO");
            UUID solicitud = solicitudes
                    .editar(rol, edicionQueSuma(rol, critico), como(quien))
                    .solicitudId();

            SolicitudPendiente vista = vista(solicitud);

            assertThat(vista.pidio().id()).isEqualTo(quien);
            assertThat(vista.pidio().nombre()).isNotBlank();
            assertThat(vista.recibirian()).extracting(Persona::id).containsExactly(titular);
            assertThat(vista.recibirian()).extracting(Persona::nombre).doesNotContainNull();
            assertThat(vista.permisosDeRiesgo())
                    .containsExactly((String) columna("SELECT codigo FROM identidad.permiso WHERE id = ?", critico));
            assertThat(vista.venceEn())
                    .isEqualTo(vista.solicitud().propuestaEn().plusDays(7));
        });
    }

    @Test
    @DisplayName(
            "Dado un permiso pedido para un rol · Cuando otra persona recibe el rol en la espera · Entonces no se aprueba; con los mismos titulares, si")
    void siCambianLosTitularesSePideDeNuevo() {
        enTransaccionQueSeDeshace(() -> {
            UUID quien = operador();
            UUID rol = rolDeRiesgo("MEDIO");
            var edicion = edicionQueSuma(rol, permisoDeRiesgo("CRITICO"));
            UUID vieja = solicitudes.editar(rol, edicion, como(quien)).solicitudId();
            asignar(quien, operador(), rol);

            rechazaDeshaciendo("AP-CU135-15", vieja);

            UUID nueva = solicitudes.editar(rol, edicion, como(quien)).solicitudId();
            assertThat(solicitudes
                            .aprobar(nueva, MOTIVO, EVIDENCIA, como(operador()))
                            .estado())
                    .isEqualTo("APLICADO");
        });
    }

    @Test
    @DisplayName("Dado un pedido con un titular · Cuando a esa persona le revocan el rol · Entonces tampoco se aprueba")
    void siAlguienDejaElRolTambien() {
        enTransaccionQueSeDeshace(() -> {
            UUID rol = rolDeRiesgo("MEDIO");
            fixtura.asignarRol(operador(), rol, operador());
            UUID solicitud = solicitudes
                    .editar(rol, edicionQueSuma(rol, permisoDeRiesgo("CRITICO")), como(operador()))
                    .solicitudId();
            semilla.execute(
                    "UPDATE identidad.asignacion_rol SET revocada_en = now(), motivo_revocacion = 'prueba' WHERE rol_id = ?",
                    rol);

            rechazaDeshaciendo("AP-CU135-15", solicitud);
        });
    }

    @Test
    @DisplayName(
            "Dado un pedido vencido · Cuando la misma persona lo vuelve a pedir · Entonces lo reemplaza sin esperar a nadie")
    void elVencidoSePideDeNuevo() {
        enTransaccionQueSeDeshace(() -> {
            UUID quien = operador();
            UUID destinatario = operador();
            UUID rol = rolDeRiesgo("ALTO");
            UUID viejo = pedir(quien, destinatario, rol);
            semilla.execute(
                    "UPDATE identidad.solicitud_cambio_rol SET propuesta_en = now() - interval '8 days' WHERE id = ?",
                    viejo);

            UUID nuevo = pedir(quien, destinatario, rol);

            assertThat(nuevo).isNotEqualTo(viejo);
            assertThat(estado(viejo)).isEqualTo("VENCIDA");
            rechaza("AP-CU135-14", () -> solicitudes.aprobar(viejo, MOTIVO, EVIDENCIA, como(operador())));
            solicitudes.aprobar(nuevo, MOTIVO, EVIDENCIA, como(operador()));
            assertThat(asignaciones(destinatario)).isEqualTo(1);
        });
    }

    @Test
    @DisplayName(
            "Dada una aprobacion en curso · Cuando a la vez se da ese rol en el acto · Entonces no lo recibe nadie que quien aprueba no vio")
    void darloMientrasSeAprueba() throws Exception {
        Carrera c = new Carrera();

        var aLaVez = c.enCurso(
                () -> solicitudes.aprobar(c.solicitud, MOTIVO, EVIDENCIA, como(c.aprobador)),
                () -> asignar(c.quien, c.nuevo, c.rol));

        assertThat(aLaVez).isEqualTo("AP-CU135-15");
        assertThat(asignaciones(c.nuevo)).isZero();
        assertThat(permisosCriticosDe(c.rol)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado el rol que se esta dando · Cuando a la vez se aprueba sumarle un permiso critico · Entonces la aprobacion se rechaza entera")
    void aprobarloMientrasSeDa() throws Exception {
        Carrera c = new Carrera();

        var aLaVez = c.enCurso(
                () -> asignar(c.quien, c.nuevo, c.rol),
                () -> solicitudes.aprobar(c.solicitud, MOTIVO, EVIDENCIA, como(c.aprobador)));

        assertThat(aLaVez).isEqualTo("AP-CU135-15");
        assertThat(asignaciones(c.nuevo)).isEqualTo(1);
        assertThat(permisosCriticosDe(c.rol)).isZero();
        assertThat(estado(c.solicitud)).isEqualTo("PENDIENTE");
    }

    /** Un rol sin titulares, con un permiso critico pedido. Se confirma: una carrera no se ve dentro de una transaccion. */
    private static final class Carrera {
        private UUID quien;
        private UUID aprobador;
        private UUID nuevo;
        private UUID rol;
        private UUID solicitud;

        Carrera() {
            transaccion.executeWithoutResult(estado -> {
                quien = operador();
                aprobador = operador();
                nuevo = operador();
                rol = rolDeRiesgo("MEDIO");
                ROLES_CONFIRMADOS.add(rol);
                solicitud = solicitudes
                        .editar(rol, edicionQueSuma(rol, permisoDeRiesgo("CRITICO")), como(quien))
                        .solicitudId();
            });
        }

        /** Hace el primer acto y, antes de confirmarlo, larga el segundo y espera a verlo frenado. Devuelve como termino. */
        String enCurso(Runnable primero, Runnable segundo) throws Exception {
            CompletableFuture<String> otro = new CompletableFuture<>();
            transaccion.executeWithoutResult(estado -> {
                primero.run();
                Thread hilo = new Thread(() -> otro.complete(codigoDe(segundo)));
                hilo.start();
                esperarQueSeFrene();
            });
            return otro.get(20, TimeUnit.SECONDS);
        }

        private static String codigoDe(Runnable acto) {
            try {
                transaccion.executeWithoutResult(estado -> acto.run());
                return "entro";
            } catch (ErrorDeNegocio e) {
                return e.codigo().valor();
            } catch (RuntimeException e) {
                return e.toString();
            }
        }

        private static void esperarQueSeFrene() {
            Espera.hasta(
                    Duration.ofSeconds(15),
                    Duration.ofMillis(50),
                    "el segundo acto espera el candado",
                    () -> (Integer) columna(
                                    "SELECT count(*)::int FROM pg_locks WHERE locktype = 'advisory' AND NOT granted")
                            > 0);
        }
    }

    /** Las carreras confirman de verdad: lo que dejaron en la bandeja compartida se borra, o lo ven las demas clases. */
    @AfterEach
    void limpiarLasCarreras() {
        for (UUID rol : ROLES_CONFIRMADOS) {
            semilla.execute("DELETE FROM identidad.solicitud_cambio_rol WHERE rol_id = ?", rol);
        }
        ROLES_CONFIRMADOS.clear();
    }

    private static void rechazaDeshaciendo(String codigo, UUID solicitud) {
        rechaza(codigo, () -> solicitudes.aprobar(solicitud, MOTIVO, EVIDENCIA, como(operador())));
        // Las piezas armadas a mano comparten la transaccion de la prueba: lo que el rechazo deshace en produccion
        // (@Transactional) se deshace aca, y lo prueban las dos carreras con transacciones propias.
        semilla.execute(
                """
                DELETE FROM identidad.rol_permiso rp USING identidad.permiso p, identidad.solicitud_cambio_rol s
                 WHERE p.id = rp.permiso_id AND p.nivel_riesgo = 'CRITICO' AND rp.rol_id = s.rol_id AND s.id = ?
                """,
                solicitud);
    }

    private static SolicitudPendiente vista(UUID solicitud) {
        return solicitudes.solicitudesPendientes(como(operador())).stream()
                .filter(s -> s.solicitud().id().equals(solicitud))
                .findFirst()
                .orElseThrow();
    }

    private static String estado(UUID solicitud) {
        return (String) columna("SELECT estado FROM identidad.solicitud_cambio_rol WHERE id = ?", solicitud);
    }

    private static int permisosCriticosDe(UUID rol) {
        return (Integer) columna(
                """
                SELECT count(*)::int FROM identidad.rol_permiso rp JOIN identidad.permiso p ON p.id = rp.permiso_id
                 WHERE rp.rol_id = ? AND p.nivel_riesgo = 'CRITICO'
                """,
                rol);
    }
}
