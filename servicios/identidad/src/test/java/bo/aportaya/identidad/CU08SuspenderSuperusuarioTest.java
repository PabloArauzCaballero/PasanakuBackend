package bo.aportaya.identidad;

import static bo.aportaya.identidad.web.generado.modelo.EntradaActualizarUsuarioInterno.EstadoEnum.ACTIVO;
import static bo.aportaya.identidad.web.generado.modelo.EntradaActualizarUsuarioInterno.EstadoEnum.SUSPENDIDO;
import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.identidad.aplicacion.SolicitudPendiente;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-08 contra PostgreSQL · la emergencia: una persona suspende a un superusuario y otra lo revisa (condicion 268). */
class CU08SuspenderSuperusuarioTest extends BaseDeSuperusuarios {

    @Test
    @DisplayName(
            "Dado un superusuario con la cuenta tomada · Cuando una sola persona lo suspende · Entonces pierde el acceso en el acto y queda por revisar")
    void suspenderEsInmediato() {
        enTransaccionQueSeDeshace(() -> {
            UUID tomada = superusuario();
            superusuario();
            fixtura.sesionAbierta(tomada);

            var ficha = cambiarEstado(operador(), tomada, SUSPENDIDO);

            assertThat(estadoDe(tomada)).isEqualTo("SUSPENDIDO");
            assertThat(asignaciones(tomada)).isZero();
            assertThat(sesionesVivas(tomada)).isZero();
            assertThat(ficha.getRevisionDeSuspension().getSinOtroSuperusuario()).isFalse();
            assertThat(alarma("cuantas")).isEqualTo(1L);
            assertThat(alarma("quedan")).isEqualTo(1L);
        });
    }

    @Test
    @DisplayName(
            "Dada una suspensión por revisar · Cuando se quiere reactivar o dar de baja sin revisarla · Entonces se rechaza con SUSPENSION_POR_REVISAR")
    void nadieLaSaltea() {
        enTransaccionQueSeDeshace(() -> {
            UUID tomada = superusuario();
            superusuario();
            UUID quien = operador();
            UUID solicitud = suspender(quien, tomada);

            rechaza("AP-CU08-23", () -> cambiarEstado(quien, tomada, ACTIVO));
            rechaza("AP-CU08-23", () -> baja.ejecutar(tomada, MOTIVO_LARGO, EVIDENCIA, como(quien)));
            rechaza("AP-CU135-12", () -> solicitudes.aprobar(solicitud, MOTIVO, EVIDENCIA, como(quien)));
            assertThat(estadoDe(tomada)).isEqualTo("SUSPENDIDO");
        });
    }

    @Test
    @DisplayName(
            "Dada una suspensión por revisar · Cuando otra persona la confirma · Entonces la cuenta sigue suspendida, la alarma se apaga y ya se puede dar de baja")
    void confirmada() {
        enTransaccionQueSeDeshace(() -> {
            UUID tomada = superusuario();
            superusuario();
            UUID quien = operador();
            UUID solicitud = suspender(quien, tomada);
            // Quien suspendio puede ya no estar, y pueden pasar mas de siete dias: igual hay que poder revisarla.
            semilla.execute("UPDATE identidad.usuario SET estado = 'SUSPENDIDO' WHERE id = ?", quien);
            semilla.execute(
                    "UPDATE identidad.solicitud_cambio_rol SET propuesta_en = now() - interval '9 days' WHERE id = ?",
                    solicitud);

            solicitudes.aprobar(solicitud, MOTIVO, EVIDENCIA, como(operador()));

            assertThat(estadoDe(tomada)).isEqualTo("SUSPENDIDO");
            assertThat(alarma("cuantas")).isZero();
            assertThat(eventos("identidad.usuario_interno_suspension_revisada", tomada))
                    .isEqualTo(1);
            assertThat(baja.ejecutar(tomada, MOTIVO_LARGO, EVIDENCIA, como(operador()))
                            .estado())
                    .isEqualTo("BAJA_LABORAL");
        });
    }

    @Test
    @DisplayName(
            "Dada una suspensión que no correspondía · Cuando otra persona la rechaza · Entonces la cuenta vuelve activa y sin roles")
    void noCorrespondia() {
        enTransaccionQueSeDeshace(() -> {
            UUID tomada = superusuario();
            superusuario();
            UUID solicitud = suspender(operador(), tomada);

            solicitudes.rechazar(solicitud, MOTIVO, EVIDENCIA, como(operador()));

            assertThat(estadoDe(tomada)).isEqualTo("ACTIVO");
            assertThat(asignaciones(tomada)).isZero();
            assertThat(alarma("cuantas")).isZero();
        });
    }

    @Test
    @DisplayName(
            "Dado el último superusuario con la cuenta tomada · Cuando se lo suspende · Entonces se permite y se avisa que no queda ninguno")
    void elUltimoAvisa() {
        enTransaccionQueSeDeshace(() -> {
            UUID ultimo = superusuario();
            invitadoComoSuperusuario();

            var ficha = cambiarEstado(operador(), ultimo, SUSPENDIDO);

            assertThat(ficha.getRevisionDeSuspension().getSinOtroSuperusuario()).isTrue();
            assertThat(alarma("quedan")).isZero();
            assertThat(solicitudes.solicitudesPendientes(como(operador())))
                    .filteredOn(p ->
                            p.afectado().map(SolicitudPendiente.Persona::id).equals(Optional.of(ultimo)))
                    .singleElement()
                    .satisfies(p -> {
                        assertThat(p.sinOtroSuperusuario()).isTrue();
                        assertThat(p.afectado().orElseThrow().nombre()).isNotBlank();
                        assertThat(p.permisosDeRiesgo()).isEmpty();
                    });
        });
    }

    @Test
    @DisplayName("Dado un operador sin SUPER_ADMIN · Cuando se lo suspende · Entonces no queda nada por revisar")
    void losDemasIgualQueAntes() {
        enTransaccionQueSeDeshace(() -> {
            UUID persona = operador();
            asignar(operador(), persona, rol("GU_B_LEER_A"));

            assertThat(cambiarEstado(operador(), persona, SUSPENDIDO).getRevisionDeSuspension())
                    .isNull();
            assertThat(cambiarEstado(operador(), persona, ACTIVO).getEstado()).isEqualTo("ACTIVO");
        });
    }

    private static UUID suspender(UUID quien, UUID aQuien) {
        return cambiarEstado(quien, aQuien, SUSPENDIDO)
                .getRevisionDeSuspension()
                .getSolicitudId();
    }

    /** Lo que mira ALR-65. */
    private static Long alarma(String columna) {
        var fila = semilla.fetchSingle("SELECT cuantas, quedan FROM aportes.fn_ops_superusuarios_por_revisar()");
        return fila.get(columna, Long.class);
    }
}
