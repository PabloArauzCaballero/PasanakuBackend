package bo.aportaya.organizador;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.organizador.aplicacion.AdministradorDelGrupo;
import bo.aportaya.organizador.aplicacion.AdministradorDelGrupo.GrupoDeLasTareas;
import bo.aportaya.organizador.aplicacion.AdministradorDelGrupo.NoEsDelGrupo;
import bo.aportaya.organizador.aplicacion.CU95DefinirAutomatizacion.EntradaRegla;
import bo.aportaya.organizador.aplicacion.CU96EjecutarTarea.EntradaProgramacion;
import bo.aportaya.organizador.dominio.puertos.AdministracionDelGrupo;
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
 * H1.S1.M2 (BOLA) · quien tiene el permiso {@code ORGANIZADOR} no programa, aprueba ni anota la ejecucion de una tarea de
 * OTRO grupo. Contra PostgreSQL real (el grupo de cada tarea sale de su fila) y un doble del puerto hacia {@code grupos} en
 * tres niveles (regla 65): correcto (administra el grupo), limite (administra OTRO grupo; tarea inexistente; backoffice y
 * sistema) e invalido ({@code grupos} no responde). Pendiente: el contrato real contra el proceso de {@code grupos}.
 */
class CUAdministradorDelGrupoTest extends BaseDeOrganizador {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    /** Doble: solo estos grupos son administrados por quien llama; {@code caido} = grupos no responde. */
    private static final class GruposDeEnsayo implements AdministracionDelGrupo {
        final Set<UUID> administrados = new HashSet<>();
        final List<UUID> preguntados = new ArrayList<>();
        boolean caido;

        @Override
        public Optional<Boolean> administra(UUID grupoId) {
            preguntados.add(grupoId);
            return caido ? Optional.empty() : Optional.of(administrados.contains(grupoId));
        }
    }

    private AdministradorDelGrupo guardia(GruposDeEnsayo grupos) {
        // Sin Spring no hay proxy transaccional: la lectura corta del grupo de la tarea abre su propia transaccion aca.
        var lectura = new GrupoDeLasTareas(new Datos(dsl), new AutomatizacionRepositorio()) {
            @Override
            public Optional<UUID> grupoDe(UUID tareaId, ContextoSesion ctx) {
                return transaccion.execute(t -> super.grupoDe(tareaId, ctx));
            }
        };
        return new AdministradorDelGrupo(grupos, lectura);
    }

    private record Tarea(UUID tareaId, UUID grupoId) {}

    private Tarea tareaDeUnGrupo() {
        ContextoSesion ctx = contextoDe(fixtura.usuario());
        var definida = transaccion.execute(t -> reglaCU.definir(
                new EntradaRegla(
                        "REGLA-" + UUID.randomUUID().toString().substring(0, 8),
                        "Regla de prueba",
                        "EVENTO",
                        "aporte.vencido",
                        "dias_para_vencer = 3",
                        "ENVIAR_RECORDATORIO",
                        false,
                        80),
                ctx));
        transaccion.execute(t -> reglaCU.activar(definida.reglaId(), ctx));
        UUID grupo = fixtura.grupo();
        var tarea = transaccion.execute(t -> tareaCU.programar(
                new EntradaProgramacion(
                        definida.reglaId(),
                        grupo,
                        OffsetDateTime.now(ZoneOffset.UTC).plusHours(1)),
                ctx));
        return new Tarea(tarea.tareaId(), grupo);
    }

    private ContextoSesion como(String rol) {
        return ContextoSesion.de(
                fixtura.usuario(), rol, new Traza(UUID.randomUUID().toString()));
    }

    @Test
    @DisplayName(
            "correcto · quien administra el grupo de la tarea la aprueba y anota; quien administra el grupo programa")
    void administraSuGrupo() {
        Tarea t = tareaDeUnGrupo();
        var grupos = new GruposDeEnsayo();
        grupos.administrados.add(t.grupoId());
        var ctx = como("PARTICIPANTE");

        assertThatCode(() -> guardia(grupos).exigirDeLaTarea(t.tareaId(), ctx)).doesNotThrowAnyException();
        assertThatCode(() -> guardia(grupos).exigirDelGrupo(t.grupoId(), ctx)).doesNotThrowAnyException();
        assertThat(grupos.preguntados).containsExactly(t.grupoId(), t.grupoId());
    }

    @Test
    @DisplayName("limite · tareaDeOtroGrupo: administrar OTRO grupo no basta, 404 AP-CU96-07 en las tres operaciones")
    void tareaDeOtroGrupo() {
        Tarea t = tareaDeUnGrupo();
        var grupos = new GruposDeEnsayo();
        grupos.administrados.add(UUID.randomUUID());
        var ctx = como("PARTICIPANTE");

        assertThatThrownBy(() -> guardia(grupos).exigirDeLaTarea(t.tareaId(), ctx))
                .isInstanceOf(NoEsDelGrupo.class)
                .satisfies(e -> assertThat(((NoEsDelGrupo) e).codigo().valor()).isEqualTo("AP-CU96-07"));
        assertThatThrownBy(() -> guardia(grupos).exigirDelGrupo(t.grupoId(), ctx))
                .isInstanceOf(NoEsDelGrupo.class);
    }

    @Test
    @DisplayName("limite · una tarea inexistente responde IGUAL que una ajena y no le pregunta nada a grupos")
    void tareaInexistente() {
        var grupos = new GruposDeEnsayo();
        grupos.administrados.add(UUID.randomUUID());

        assertThatThrownBy(() -> guardia(grupos).exigirDeLaTarea(UUID.randomUUID(), como("PARTICIPANTE")))
                .isInstanceOf(NoEsDelGrupo.class)
                .hasMessage("Ese recurso no existe.");
        assertThat(grupos.preguntados).isEmpty();
    }

    @Test
    @DisplayName("limite · backoffice y sistema no son «de un grupo»: pasan sin preguntar")
    void backofficeYSistema() {
        Tarea t = tareaDeUnGrupo();
        var grupos = new GruposDeEnsayo();

        assertThatCode(() -> guardia(grupos).exigirDeLaTarea(t.tareaId(), como("BACKOFFICE")))
                .doesNotThrowAnyException();
        assertThatCode(() -> guardia(grupos)
                        .exigirDeLaTarea(
                                t.tareaId(),
                                ContextoSesion.deSistema(
                                        UUID.randomUUID(),
                                        new Traza(UUID.randomUUID().toString()))))
                .doesNotThrowAnyException();
        assertThat(grupos.preguntados).isEmpty();
    }

    @Test
    @DisplayName("invalido · grupos no responde: 503 AP-CU96-08 reintentable, nunca un «si» supuesto")
    void gruposNoResponde() {
        Tarea t = tareaDeUnGrupo();
        var grupos = new GruposDeEnsayo();
        grupos.caido = true;
        var ctx = como("PARTICIPANTE");

        assertThatThrownBy(() -> guardia(grupos).exigirDeLaTarea(t.tareaId(), ctx))
                .isInstanceOf(ServicioNoDisponible.class)
                .satisfies(e ->
                        assertThat(((ServicioNoDisponible) e).codigo().valor()).isEqualTo("AP-CU96-08"));
        assertThatThrownBy(() -> guardia(grupos).exigirDelGrupo(t.grupoId(), ctx))
                .isInstanceOf(ServicioNoDisponible.class);
    }
}
