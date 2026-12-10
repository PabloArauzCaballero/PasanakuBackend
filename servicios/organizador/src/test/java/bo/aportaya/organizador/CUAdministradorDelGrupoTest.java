package bo.aportaya.organizador;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.organizador.aplicacion.AdministradorDelGrupo;
import bo.aportaya.organizador.aplicacion.AdministradorDelGrupo.GrupoDeLasTareas;
import bo.aportaya.organizador.aplicacion.AdministradorDelGrupo.NoEsDelGrupo;
import bo.aportaya.organizador.aplicacion.CU95DefinirAutomatizacion.EntradaRegla;
import bo.aportaya.organizador.aplicacion.CU96EjecutarTarea.EntradaProgramacion;
import bo.aportaya.organizador.dominio.AdministradoresDeGrupo;
import bo.aportaya.organizador.infraestructura.AutomatizacionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H1.S2.M3 (BOLA) · quien tiene el permiso {@code ORGANIZADOR} no puede programar, aprobar ni anotar la ejecucion de la
 * tarea de OTRO grupo. Contra PostgreSQL real (el grupo de cada tarea sale de su fila) y un doble del puerto hacia
 * {@code grupos} en tres niveles (regla 65): correcto (administra el grupo), limite (administra OTRO grupo; tarea
 * inexistente; backoffice y sistema) e invalido ({@code grupos} no responde). Lo que sigue pendiente es el contrato real
 * contra el proceso de {@code grupos} (ver el pacto del consumidor).
 */
class CUAdministradorDelGrupoTest extends BaseDeOrganizador {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    /** Doble: solo estos grupos son administrados por quien llama; {@code caido} = grupos no responde. */
    private static final class GruposDeEnsayo implements AdministradoresDeGrupo {
        final Set<UUID> administrados = new HashSet<>();
        final List<UUID> preguntados = new ArrayList<>();
        boolean caido;

        @Override
        public Optional<Boolean> administra(UUID grupoId) {
            preguntados.add(grupoId);
            return caido ? Optional.empty() : Optional.of(administrados.contains(grupoId));
        }
    }

    private static AdministradorDelGrupo con(GruposDeEnsayo grupos) {
        // En produccion la lectura corta corre en la transaccion de solo lectura que le pone Spring; aca se arma a
        // mano.
        var tareas = new GrupoDeLasTareas(new Datos(dsl), new AutomatizacionRepositorio()) {
            @Override
            public Optional<UUID> grupoDeLaTarea(UUID tareaId, ContextoSesion ctx) {
                return transaccion.execute(t -> super.grupoDeLaTarea(tareaId, ctx));
            }
        };
        return new AdministradorDelGrupo(grupos, tareas);
    }

    private record Tarea(UUID id, UUID grupoId, ContextoSesion ctx) {}

    private Tarea tarea() {
        ContextoSesion ctx = contextoDe(fixtura.usuario());
        String codigo = "REGLA-" + UUID.randomUUID().toString().substring(0, 8);
        var regla = transaccion.execute(t -> reglaCU.definir(
                new EntradaRegla(
                        codigo,
                        "Regla de prueba",
                        "EVENTO",
                        "aporte.vencido",
                        "dias_para_vencer = 3",
                        "ENVIAR_RECORDATORIO",
                        false,
                        61),
                ctx));
        transaccion.execute(t -> reglaCU.activar(regla.reglaId(), ctx));
        UUID grupo = fixtura.grupo();
        administradores.administra(
                grupo, ctx.usuarioId()); // el guardian del caso de uso (doble de grupos) deja programar
        var salida = transaccion.execute(t -> tareaCU.programar(
                new EntradaProgramacion(
                        regla.reglaId(),
                        grupo,
                        OffsetDateTime.now(ZoneOffset.UTC).plusHours(1)),
                ctx));
        return new Tarea(salida.tareaId(), grupo, ctx);
    }

    private static ContextoSesion como(String rol) {
        return ContextoSesion.de(
                UUID.randomUUID(), rol, new Traza(UUID.randomUUID().toString()));
    }

    @Test
    @DisplayName("CORRECTO · el organizador del grupo de la tarea pasa, y se le pregunto por ESE grupo")
    void elOrganizadorDelGrupoPasa() {
        var t = tarea();
        var grupos = new GruposDeEnsayo();
        grupos.administrados.add(t.grupoId());

        con(grupos).exigirDeLaTarea(t.id(), t.ctx());
        con(grupos).exigirDelGrupo(t.grupoId(), t.ctx());

        assertThat(grupos.preguntados).containsExactly(t.grupoId(), t.grupoId());
    }

    @Test
    @DisplayName("LIMITE · el organizador de OTRO grupo recibe NoEsDelGrupo (404) al aprobar/anotar y al programar")
    void elOrganizadorDeOtroGrupoNoPasa() {
        var t = tarea();
        var grupos = new GruposDeEnsayo();
        grupos.administrados.add(UUID.randomUUID());

        assertThatThrownBy(() -> con(grupos).exigirDeLaTarea(t.id(), t.ctx())).isInstanceOf(NoEsDelGrupo.class);
        assertThatThrownBy(() -> con(grupos).exigirDelGrupo(t.grupoId(), t.ctx()))
                .isInstanceOf(NoEsDelGrupo.class);
    }

    @Test
    @DisplayName("LIMITE · una tarea inexistente responde igual que una ajena y no se le pregunta nada a grupos")
    void tareaInexistente() {
        var grupos = new GruposDeEnsayo();

        assertThatThrownBy(() -> con(grupos).exigirDeLaTarea(UUID.randomUUID(), contextoDe(UUID.randomUUID())))
                .isInstanceOf(NoEsDelGrupo.class);
        assertThat(grupos.preguntados).isEmpty();
    }

    @Test
    @DisplayName("LIMITE · el backoffice y el sistema no son «de un grupo»: no se les pregunta")
    void backofficeYSistema() {
        var t = tarea();
        var grupos = new GruposDeEnsayo();

        con(grupos).exigirDeLaTarea(t.id(), como("BACKOFFICE"));
        con(grupos).exigirDelGrupo(t.grupoId(), como("BACKOFFICE"));

        assertThat(grupos.preguntados).isEmpty();
    }

    @Test
    @DisplayName("INVALIDO · grupos no responde: 503 reintentable, nunca un «si» supuesto")
    void gruposCaido() {
        var t = tarea();
        var grupos = new GruposDeEnsayo();
        grupos.caido = true;

        assertThatThrownBy(() -> con(grupos).exigirDeLaTarea(t.id(), t.ctx())).isInstanceOf(ServicioNoDisponible.class);
        assertThatThrownBy(() -> con(grupos).exigirDelGrupo(t.grupoId(), t.ctx()))
                .isInstanceOf(ServicioNoDisponible.class);
    }
}
