package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.notificaciones.aplicacion.AvisoDelFondoDelGrupo;
import bo.aportaya.notificaciones.dominio.puertos.GruposParaAvisos;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** ADR-056 · el aviso al grupo sobre su fondo. grupos es un doble. Datos sinteticos. */
class CU80AvisoDelFondoDelGrupoTest extends BaseDeAvisosDelCiclo {

    private static AvisoDelFondoDelGrupo caso(GruposParaAvisos grupos) {
        return new AvisoDelFondoDelGrupo(new Datos(dsl), new NotificacionRepositorio(), despachoCU, grupos);
    }

    private static int avisar(GruposParaAvisos grupos, UUID evento, UUID grupo) {
        return comoServicio(() -> caso(grupos).avisar(evento, grupo, UUID.randomUUID()));
    }

    private List<String> bandeja(UUID persona) {
        return dslFixtura
                .fetch("SELECT titulo FROM notificaciones.bandeja_entrada WHERE usuario_id = ?", persona)
                .getValues(0, String.class);
    }

    @Test
    @DisplayName("evento duplicado: cada integrante recibe el aviso una sola vez; un grupo desconocido no avisa")
    void unaVez() {
        UUID persona = fixtura.usuario();
        UUID grupo = UUID.randomUUID();
        GruposParaAvisos grupos = (id, correlacion) -> id.equals(grupo)
                ? Optional.of(new GruposParaAvisos.Grupo(
                        id,
                        "Los Pinos",
                        2,
                        null,
                        List.of(
                                new GruposParaAvisos.Integrante(UUID.randomUUID(), persona, null, null),
                                new GruposParaAvisos.Integrante(UUID.randomUUID(), persona, null, null))))
                : Optional.empty();
        UUID evento = UUID.randomUUID();

        assertThat(avisar(grupos, evento, grupo)).isEqualTo(1);
        assertThat(avisar(grupos, evento, grupo)).isZero();
        assertThat(avisar(grupos, UUID.randomUUID(), UUID.randomUUID())).isZero();

        assertThat(bandeja(persona)).containsExactly("El fondo de tu grupo necesita atención");
    }
}
