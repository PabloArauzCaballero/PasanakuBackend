package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.aplicacion.GobiernoDeAccesos.PedidoDeAsignacion;
import bo.aportaya.identidad.web.generado.modelo.EntradaActualizarUsuarioInterno;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

/**
 * F1.L4.M10 (IDCU-SEG-076 / IDCU-DUP-INT-103) contra PostgreSQL real: el personal interno es el unico que se gestiona por
 * {@code /usuarios-internos}, la activacion de participantes NO pasa por ahi, y un rol fuera de la lista blanca no se
 * otorga por ningun camino (el reemplazo deprecado de roles ya no existe).
 */
class CU08PersonalInternoAcotadoTest extends BaseDeGobiernoCU08 {

    private static UUID participante() {
        // Un participante: usuario sin perfil interno (estado PENDIENTE_VERIFICACION, como un alta sin KYC aprobado).
        UUID usuario = fixtura.usuario(
                "+5917" + (3_000_000 + ThreadLocalRandom.current().nextInt(900_000)));
        semilla.execute("UPDATE identidad.usuario SET estado = 'PENDIENTE_VERIFICACION' WHERE id = ?", usuario);
        return usuario;
    }

    @Test
    @DisplayName(
            "Dado un participante que NO es personal interno · Cuando un administrador intenta activarlo por /usuarios-internos · Entonces no es personal interno (404 en la ruta) y su estado NO cambia")
    void unParticipanteNoSeActivaPorLaRutaDelPersonal() {
        enTransaccionQueSeDeshace(() -> {
            UUID administrador = operador();
            UUID participante = participante();
            UUID interno = operador();
            assertThat(gestion.esInterno(participante, como(administrador))).isFalse();
            assertThat(gestion.esInterno(interno, como(administrador))).isTrue();

            var entrada = new EntradaActualizarUsuarioInterno();
            entrada.setEstado(EntradaActualizarUsuarioInterno.EstadoEnum.ACTIVO);
            entrada.setMotivo("Activar a un participante saltando el KYC");
            entrada.setEvidenciaMfa(EVIDENCIA);
            // Aunque el controlador ya responde 404, el caso de uso tampoco lo toca: no existe como interno.
            assertThatThrownBy(() -> gestion.actualizar(participante, entrada, como(administrador)))
                    .isInstanceOf(ErrorDeNegocio.class);

            assertThat(columna("SELECT estado FROM identidad.usuario WHERE id = ?", participante))
                    .isEqualTo("PENDIENTE_VERIFICACION");
        });
    }

    @Test
    @DisplayName(
            "Dado un participante · Cuando se completa su fecha de nacimiento por la ruta del personal · Entonces tampoco se toca (el JOIN a usuario_interno es obligatorio)")
    void unParticipanteNoCompletaFechaPorLaRutaDelPersonal() {
        enTransaccionQueSeDeshace(() -> {
            UUID administrador = operador();
            UUID participante = participante();
            semilla.execute("UPDATE identidad.usuario SET fecha_nacimiento = NULL WHERE id = ?", participante);

            var entrada = new EntradaActualizarUsuarioInterno();
            entrada.setFechaNacimiento(java.time.LocalDate.of(1990, 1, 1));
            entrada.setMotivo("Completar la fecha de una persona que no es del personal");
            entrada.setEvidenciaMfa(EVIDENCIA);
            assertThatThrownBy(() -> gestion.actualizar(participante, entrada, como(administrador)))
                    .isInstanceOf(ErrorDeNegocio.class);

            assertThat(columna("SELECT fecha_nacimiento FROM identidad.usuario WHERE id = ?", participante))
                    .isNull();
        });
    }

    @Test
    @DisplayName(
            "Dado personal interno dado de baja · Cuando se intenta reactivarlo por el PATCH · Entonces se rechaza: la baja no se deshace con un cambio de estado")
    void laBajaNoSeReactivaConUnPatch() {
        enTransaccionQueSeDeshace(() -> {
            UUID administrador = operador();
            UUID empleado = operador();
            semilla.execute("UPDATE identidad.usuario SET estado = 'BAJA_LABORAL' WHERE id = ?", empleado);

            var entrada = new EntradaActualizarUsuarioInterno();
            entrada.setEstado(EntradaActualizarUsuarioInterno.EstadoEnum.ACTIVO);
            entrada.setMotivo("Reactivar a quien se dio de baja");
            entrada.setEvidenciaMfa(EVIDENCIA);
            assertThatThrownBy(() -> gestion.actualizar(empleado, entrada, como(administrador)))
                    .isInstanceOf(ErrorDeNegocio.class);

            assertThat(columna("SELECT estado FROM identidad.usuario WHERE id = ?", empleado))
                    .isEqualTo("BAJA_LABORAL");
        });
    }

    @Test
    @DisplayName(
            "Dado un rol de servicio, de participante o de ambito grupo · Cuando un administrador lo asigna a personal interno · Entonces 403 (fuera de la lista blanca) y no se escribe ninguna asignacion")
    void unRolFueraDeLaListaBlancaNoSeOtorga() {
        enTransaccionQueSeDeshace(() -> {
            UUID administrador = operador();
            UUID destino = operador();
            String sufijo = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
            UUID deServicio = rolLlamado("SERVICIO_" + sufijo);
            UUID participante = rolLlamado("PARTICIPANTE");
            UUID deGrupo = UUID.randomUUID();
            semilla.execute(
                    "INSERT INTO identidad.rol (id, codigo, nombre, ambito, es_sistema) VALUES (?, ?, ?, 'GRUPO', false)",
                    deGrupo,
                    "GRUPO_" + sufijo,
                    "GRUPO_" + sufijo);

            for (UUID rol : new UUID[] {deServicio, participante}) {
                assertThatThrownBy(() -> asignar(administrador, destino, rol))
                        .isInstanceOf(AccessDeniedException.class);
            }
            assertThatThrownBy(() -> gobierno.asignar(
                            new PedidoDeAsignacion(
                                    destino,
                                    deGrupo,
                                    "GRUPO",
                                    Optional.of(UUID.randomUUID()),
                                    Optional.empty(),
                                    "Intento de asignar un rol de grupo",
                                    EVIDENCIA),
                            como(administrador)))
                    .isInstanceOf(AccessDeniedException.class);

            assertThat(columna("SELECT count(*)::int FROM identidad.asignacion_rol WHERE usuario_id = ?", destino))
                    .isEqualTo(0);
        });
    }

    @Test
    @DisplayName(
            "Dado un rol de personal interno · Cuando un administrador lo asigna por el caso de uso vigente · Entonces se asigna y no se rompe lo bueno")
    void unRolDelPersonalSiSeAsigna() {
        enTransaccionQueSeDeshace(() -> {
            UUID administrador = operador();
            UUID destino = operador();
            var r = asignar(administrador, destino, rol("GU_M10_LEER"));
            assertThat(r.asignacionId()).isNotNull();
            assertThat(columna("SELECT count(*)::int FROM identidad.asignacion_rol WHERE usuario_id = ?", destino))
                    .isEqualTo(1);
        });
    }
}
