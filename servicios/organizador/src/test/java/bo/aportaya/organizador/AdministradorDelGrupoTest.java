package bo.aportaya.organizador;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.organizador.aplicacion.AdministradorDelGrupo;
import bo.aportaya.organizador.aplicacion.AdministradorDelGrupo.GrupoDeLasTareas;
import bo.aportaya.organizador.aplicacion.AdministradorDelGrupo.NoEsDelGrupo;
import bo.aportaya.organizador.dominio.AdministracionDelGrupo;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H1.S1.M9 (BOLA, regla 90.1.3) · {@code aprobarTarea}, {@code anotarEjecucion} y {@code programarTarea} solo los hace quien
 * {@code grupos} confirma que administra el grupo de la tarea. Contra DOBLES de {@code grupos} y de la lectura de la
 * tarea (regla 65), en tres niveles: correcto (administra), limite (otro grupo, tarea inexistente, sistema y backoffice) e
 * invalido ({@code grupos} caido: 503, falla cerrado). Lo que NO prueba: el proceso real de grupos (ver el pacto).
 */
class AdministradorDelGrupoTest {

    private static final UUID MI_GRUPO = UUID.fromString("c9000000-0000-4000-8000-000000000001");
    private static final UUID GRUPO_AJENO = UUID.fromString("c9000000-0000-4000-8000-000000000002");
    private static final UUID MI_TAREA = UUID.fromString("c9000000-0000-4000-8000-0000000000a1");
    private static final UUID TAREA_AJENA = UUID.fromString("c9000000-0000-4000-8000-0000000000a2");

    /** Doble de grupos: solo estos son administrados por quien llama; {@code caido} = no responde. */
    private static final class GruposDeEnsayo implements AdministracionDelGrupo {
        final Set<UUID> administrados = new HashSet<>(Set.of(MI_GRUPO));
        final List<UUID> preguntados = new ArrayList<>();
        boolean caido;

        @Override
        public Optional<Boolean> administra(UUID grupoId) {
            preguntados.add(grupoId);
            return caido ? Optional.empty() : Optional.of(administrados.contains(grupoId));
        }
    }

    private static AdministradorDelGrupo con(GruposDeEnsayo grupos) {
        Map<UUID, UUID> grupoDeCadaTarea = new HashMap<>(Map.of(MI_TAREA, MI_GRUPO, TAREA_AJENA, GRUPO_AJENO));
        var tareas = new GrupoDeLasTareas(null, null) {
            @Override
            public Optional<UUID> grupoDeLaTarea(UUID tareaId, ContextoSesion ctx) {
                return Optional.ofNullable(grupoDeCadaTarea.get(tareaId));
            }
        };
        return new AdministradorDelGrupo(grupos, tareas);
    }

    private static ContextoSesion como(String rol) {
        return ContextoSesion.de(
                UUID.randomUUID(), rol, new Traza(UUID.randomUUID().toString()));
    }

    @Test
    @DisplayName("correcto · quien administra el grupo de la tarea pasa, y se le pregunta a grupos por ESE grupo")
    void administra() {
        var grupos = new GruposDeEnsayo();
        var administrador = con(grupos);

        assertThatCode(() -> administrador.exigirDeLaTarea(MI_TAREA, como("ORGANIZADOR")))
                .doesNotThrowAnyException();
        assertThatCode(() -> administrador.exigirDelGrupo(MI_GRUPO, como("ORGANIZADOR")))
                .doesNotThrowAnyException();
        assertThat(grupos.preguntados).containsExactly(MI_GRUPO, MI_GRUPO);
    }

    @Test
    @DisplayName(
            "limite · la tarea de OTRO grupo y una tarea inexistente: el MISMO 404 (AP-CU96-05), no se cuenta si existe")
    void ajenaEInexistenteSonIguales() {
        var administrador = con(new GruposDeEnsayo());

        assertThatThrownBy(() -> administrador.exigirDeLaTarea(TAREA_AJENA, como("ORGANIZADOR")))
                .isInstanceOf(NoEsDelGrupo.class)
                .hasMessage("Esa tarea no existe.")
                .extracting(e -> ((NoEsDelGrupo) e).codigo().valor())
                .isEqualTo("AP-CU96-05");
        assertThatThrownBy(() -> administrador.exigirDeLaTarea(UUID.randomUUID(), como("ORGANIZADOR")))
                .isInstanceOf(NoEsDelGrupo.class)
                .hasMessage("Esa tarea no existe.");
    }

    @Test
    @DisplayName("limite · programar sobre un grupo que no administra: 404 y nada se programa")
    void programarEnGrupoAjeno() {
        var administrador = con(new GruposDeEnsayo());

        assertThatThrownBy(() -> administrador.exigirDelGrupo(GRUPO_AJENO, como("ORGANIZADOR")))
                .isInstanceOf(NoEsDelGrupo.class);
    }

    @Test
    @DisplayName("limite · el sistema y el backoffice no son «de un grupo»: no se les pregunta a grupos")
    void sistemaYBackofficeNoSePreguntan() {
        var grupos = new GruposDeEnsayo();
        grupos.caido = true;
        var administrador = con(grupos);

        assertThatCode(() -> administrador.exigirDeLaTarea(TAREA_AJENA, como("BACKOFFICE")))
                .doesNotThrowAnyException();
        assertThatCode(() -> administrador.exigirDeLaTarea(
                        TAREA_AJENA,
                        ContextoSesion.deSistema(
                                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()))))
                .doesNotThrowAnyException();
        assertThat(grupos.preguntados).isEmpty();
    }

    @Test
    @DisplayName("invalido · grupos no responde: 503 reintentable (AP-CU96-06), falla cerrado, nunca un «si» supuesto")
    void gruposCaido() {
        var grupos = new GruposDeEnsayo();
        grupos.caido = true;
        var administrador = con(grupos);

        assertThatThrownBy(() -> administrador.exigirDeLaTarea(MI_TAREA, como("ORGANIZADOR")))
                .isInstanceOf(ServicioNoDisponible.class)
                .extracting(e -> ((ServicioNoDisponible) e).codigo().valor())
                .isEqualTo("AP-CU96-06");
        assertThatThrownBy(() -> administrador.exigirDelGrupo(MI_GRUPO, como("ORGANIZADOR")))
                .isInstanceOf(ServicioNoDisponible.class);
    }

    @Test
    @DisplayName("invalido · una tarea inexistente no llega a preguntarle nada a grupos")
    void inexistenteNoPregunta() {
        var grupos = new GruposDeEnsayo();
        var administrador = con(grupos);

        assertThatThrownBy(() -> administrador.exigirDeLaTarea(UUID.randomUUID(), como("ORGANIZADOR")))
                .isInstanceOf(NoEsDelGrupo.class);
        assertThat(grupos.preguntados).isEmpty();
    }
}
