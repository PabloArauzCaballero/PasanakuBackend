package bo.aportaya.organizador;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.organizador.aplicacion.ConsultarEstadoDeOrganizador;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H4.S5.M3 · la lectura de servicio del estado de un organizador contra PostgreSQL real, con la politica de fila de
 * {@code organizador} activa (solo el titular la ve; el servicio la lee como sistema despues de acreditarse). Tres
 * niveles: correcto, limite (estado no habilitado) e invalido (inexistente; sin identidad de servicio).
 */
class EstadoDeOrganizadorRepositorioTest extends BaseDeOrganizador {

    private final ConsultarEstadoDeOrganizador consulta = new ConsultarEstadoDeOrganizador(new Datos(dsl));

    private static ContextoSesion publicidad() {
        return ContextoSesion.de(
                UUID.randomUUID(),
                "SERVICIO_PUBLICIDAD",
                new Traza(UUID.randomUUID().toString()));
    }

    @Test
    @DisplayName("correcto: el servicio lee el estado y el usuario titular aunque la fila no sea suya")
    void correcto() {
        UUID usuario = fixtura.usuario();
        UUID organizador = fixtura.organizadorHabilitado(usuario);

        var estado = transaccion
                .execute(t -> consulta.ejecutar(organizador, publicidad()))
                .orElseThrow();

        assertThat(estado.organizadorId()).isEqualTo(organizador);
        assertThat(estado.usuarioId()).isEqualTo(usuario);
        assertThat(estado.estado()).isEqualTo("HABILITADO");
    }

    @Test
    @DisplayName("limite: un organizador SUSPENDIDO se informa tal cual; decidir es de quien pregunta")
    void suspendido() {
        UUID organizador = fixtura.organizadorHabilitado(fixtura.usuario());
        dslFixtura.execute("UPDATE organizador.organizador SET estado = 'SUSPENDIDO' WHERE id = ?", organizador);

        assertThat(transaccion
                        .execute(t -> consulta.ejecutar(organizador, publicidad()))
                        .orElseThrow()
                        .estado())
                .isEqualTo("SUSPENDIDO");
    }

    @Test
    @DisplayName("invalido: inexistente da vacio (404); el titular u otro servicio no leen por esta via")
    void invalidos() {
        java.util.Optional<ConsultarEstadoDeOrganizador.Estado> inexistente =
                transaccion.execute(t -> consulta.ejecutar(UUID.randomUUID(), publicidad()));
        assertThat(inexistente).isEmpty();

        UUID usuario = fixtura.usuario();
        UUID organizador = fixtura.organizadorHabilitado(usuario);
        assertThatThrownBy(() -> transaccion.execute(t -> consulta.ejecutar(organizador, contextoDe(usuario))))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("SERVICIO_PUBLICIDAD");
        assertThatThrownBy(() -> transaccion.execute(t -> consulta.ejecutar(
                        organizador,
                        ContextoSesion.de(
                                UUID.randomUUID(),
                                "SERVICIO_GRUPOS",
                                new Traza(UUID.randomUUID().toString())))))
                .isInstanceOf(ErrorDeNegocio.class);
    }
}
