package bo.aportaya.conversaciones.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * L1-A8 · por que los casos de uso corren con el rol de sistema DESPUES de autorizar: con el rol real del servicio
 * ({@code SET ROLE svc_conversaciones}) la politica de fila de las tablas con {@code usuario_id} deniega por omision lo
 * ajeno, y el feed {@code evento_conversacion} es append-only. PostgreSQL real.
 */
class AislamientoDelChatTest extends BaseDelChat {

    @Test
    @DisplayName("rls: con el rol del servicio no se ve ninguna fila de participante, ni sin contexto ni con el del"
            + " titular (denegar por omision); con el de sistema, todas")
    void denegarPorOmision() {
        UUID cliente = usuario();
        UUID atencion = usuario();
        UUID c = conversacion(cliente, atencion);
        cu151.ver(c, como(atencion));
        String cuenta = "SELECT count(*) FROM conversaciones.participante_conversacion WHERE conversacion_id = ?";

        dslFixtura.transaction(cfg -> {
            var t = DSL.using(cfg);
            t.execute("SET LOCAL ROLE svc_conversaciones");
            assertThat(t.fetchOne(cuenta, c).get(0, Integer.class))
                    .as("sin contexto")
                    .isZero();
            t.execute("SELECT set_config('app.usuario_id', ?, true)", cliente.toString());
            t.execute("SELECT set_config('app.rol', 'PARTICIPANTE', true)");
            assertThat(t.fetchOne(cuenta, c).get(0, Integer.class))
                    .as("ni la propia: la tabla no esta en visibles_por_titular")
                    .isZero();
            t.execute("SELECT set_config('app.rol', 'sistema', true)");
            assertThat(t.fetchOne(cuenta, c).get(0, Integer.class))
                    .as("el sistema ve las dos")
                    .isEqualTo(2);
        });
    }

    @Test
    @DisplayName("rls: el rol del servicio no puede reescribir ni borrar el feed de la conversacion (append-only)")
    void feedAppendOnly() {
        UUID c = conversacion(usuario(), usuario());
        enviarTexto(c, contarCliente(c), "hola");

        assertThatThrownBy(() -> dslFixtura.transaction(cfg -> {
                    var t = DSL.using(cfg);
                    t.execute("SET LOCAL ROLE svc_conversaciones");
                    t.execute(
                            "UPDATE conversaciones.evento_conversacion SET tipo = 'VISTO' WHERE conversacion_id = ?",
                            c);
                }))
                .hasMessageContaining("permission denied");
        assertThatThrownBy(() -> dslFixtura.transaction(cfg -> {
                    var t = DSL.using(cfg);
                    t.execute("SET LOCAL ROLE svc_conversaciones");
                    t.execute("DELETE FROM conversaciones.evento_conversacion WHERE conversacion_id = ?", c);
                }))
                .hasMessageContaining("permission denied");
    }

    private UUID contarCliente(UUID conversacion) {
        return dslFixtura
                .fetchOne("SELECT cliente_id FROM conversaciones.conversacion WHERE id = ?", conversacion)
                .get(0, UUID.class);
    }
}
