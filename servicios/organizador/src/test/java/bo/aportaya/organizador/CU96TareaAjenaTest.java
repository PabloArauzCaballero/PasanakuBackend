package bo.aportaya.organizador;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.organizador.aplicacion.CU95DefinirAutomatizacion.EntradaRegla;
import bo.aportaya.organizador.aplicacion.CU96EjecutarTarea.EntradaEjecucion;
import bo.aportaya.organizador.aplicacion.CU96EjecutarTarea.EntradaProgramacion;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

/**
 * CU-96 · BOLA (regla 90.1.3): la tarea es del grupo, y solo quien administra ESE grupo la programa, la aprueba o anota
 * su ejecucion. Contra la base real; {@code grupos} es el doble declarado {@link AdministradoresDeEnsayo} (regla 65).
 * Tres niveles: correcto (el administrador), limite ({@code grupos} no contesta: falla cerrado) e invalido (otra
 * persona con el mismo rol, otro grupo).
 */
class CU96TareaAjenaTest extends BaseDeOrganizador {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private UUID reglaActiva(ContextoSesion ctx) {
        var definida = transaccion.execute(t -> reglaCU.definir(
                new EntradaRegla(
                        "REGLA-" + UUID.randomUUID().toString().substring(0, 8),
                        "Regla de prueba",
                        "EVENTO",
                        "aporte.vencido",
                        "dias_para_vencer = 3",
                        "EJECUTAR_ENTREGA",
                        true,
                        90),
                ctx));
        transaccion.execute(t -> reglaCU.activar(definida.reglaId(), ctx));
        return definida.reglaId();
    }

    private OffsetDateTime cuando() {
        return OffsetDateTime.now(ZoneOffset.UTC).plusHours(1);
    }

    private int ejecuciones(UUID tareaId) {
        return contar("SELECT count(*) FROM organizador.ejecucion_tarea WHERE tarea_id = ?", tareaId);
    }

    private String estado(UUID tareaId) {
        return dsl.fetchOne("SELECT estado FROM organizador.tarea_automatizada WHERE id = ?", tareaId)
                .get(0, String.class);
    }

    @Test
    @DisplayName(
            "rechaza (invalido) · otro usuario ORGANIZADOR no aprueba ni anota la tarea de un grupo que no administra")
    void ajenoNoAprueba() {
        ContextoSesion dueno = contextoDe(fixtura.usuario());
        ContextoSesion ajeno = contextoDe(fixtura.usuario());
        UUID grupo = fixtura.grupo();
        administradores.administra(grupo, dueno.usuarioId());
        UUID regla = reglaActiva(dueno);
        var tarea = transaccion.execute(t -> tareaCU.programar(new EntradaProgramacion(regla, grupo, cuando()), dueno));
        assertThat(tarea.estado()).isEqualTo("REQUIERE_APROBACION");

        assertThatThrownBy(() -> transaccion.execute(t -> tareaCU.aprobar(tarea.tareaId(), ajeno)))
                .isInstanceOf(AccessDeniedException.class);
        assertThat(estado(tarea.tareaId())).isEqualTo("REQUIERE_APROBACION");

        // Ya aprobada por quien corresponde, el ajeno tampoco anota ejecuciones.
        transaccion.execute(t -> tareaCU.aprobar(tarea.tareaId(), dueno));
        assertThat(estado(tarea.tareaId())).isEqualTo("PROGRAMADA");
        assertThatThrownBy(() -> transaccion.execute(t -> tareaCU.anotarEjecucion(
                        new EntradaEjecucion(
                                tarea.tareaId(),
                                OffsetDateTime.now(ZoneOffset.UTC).minusMinutes(5),
                                "EXITO",
                                1,
                                null,
                                null),
                        ajeno)))
                .isInstanceOf(AccessDeniedException.class);
        assertThat(ejecuciones(tarea.tareaId())).isZero();
        assertThat(estado(tarea.tareaId())).isEqualTo("PROGRAMADA");
    }

    @Test
    @DisplayName("rechaza (invalido) · quien no administra el grupo no programa tareas en el")
    void ajenoNoProgramaEnGrupoAjeno() {
        ContextoSesion dueno = contextoDe(fixtura.usuario());
        ContextoSesion ajeno = contextoDe(fixtura.usuario());
        UUID grupo = fixtura.grupo();
        administradores.administra(grupo, dueno.usuarioId());
        UUID regla = reglaActiva(ajeno);

        assertThatThrownBy(() -> transaccion.execute(
                        t -> tareaCU.programar(new EntradaProgramacion(regla, grupo, cuando()), ajeno)))
                .isInstanceOf(AccessDeniedException.class);
        assertThat(contar("SELECT count(*) FROM organizador.tarea_automatizada WHERE grupo_id = ?", grupo))
                .isZero();
    }

    @Test
    @DisplayName("rechaza (limite) · si grupos no contesta, falla cerrado (503) y no escribe nada")
    void sinRespuestaFallaCerrado() {
        ContextoSesion dueno = contextoDe(fixtura.usuario());
        UUID grupo = fixtura.grupo();
        administradores.administra(grupo, dueno.usuarioId());
        UUID regla = reglaActiva(dueno);
        var tarea = transaccion.execute(t -> tareaCU.programar(new EntradaProgramacion(regla, grupo, cuando()), dueno));

        administradores.nuncaContesta(grupo);

        assertThatThrownBy(() -> transaccion.execute(t -> tareaCU.aprobar(tarea.tareaId(), dueno)))
                .isInstanceOf(ServicioNoDisponible.class);
        assertThat(estado(tarea.tareaId())).isEqualTo("REQUIERE_APROBACION");
    }
}
