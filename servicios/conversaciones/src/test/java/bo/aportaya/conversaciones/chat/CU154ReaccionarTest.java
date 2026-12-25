package bo.aportaya.conversaciones.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.conversaciones.dominio.chat.ErroresDelChat;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-154 contra PostgreSQL real. */
class CU154ReaccionarTest extends BaseDelChat {

    @Test
    @DisplayName("Dado un mensaje visible del socio · Cuando el cliente reacciona dos veces con reacciones distintas ·"
            + " Entonces queda una sola reacción del cliente con la última elegida")
    void unaSolaReaccion() {
        UUID cliente = usuario();
        UUID atencion = usuario();
        UUID c = conversacion(cliente, atencion);
        UUID m = enviarTexto(c, atencion, "ya tenemos pan integral");

        cu154.reaccionar(c, m, "ME_GUSTA", como(cliente));
        var vista = cu154.reaccionar(c, m, "GRACIAS", como(cliente));
        cu154.reaccionar(c, m, "GRACIAS", como(cliente));

        assertThat(contar("SELECT count(*) FROM conversaciones.reaccion_chat WHERE mensaje_chat_id = ?", m))
                .isEqualTo(1);
        assertThat(vista.reacciones()).singleElement().satisfies(r -> {
            assertThat(r.reaccion()).isEqualTo("GRACIAS");
            assertThat(r.cantidad()).isEqualTo(1);
            assertThat(r.mia()).isTrue();
        });
        assertThat(eventos(c, "REACCION")).as("la repetida no emite").isEqualTo(2);
    }

    @Test
    @DisplayName(
            "Dado un mensaje borrado para todos · Cuando alguien intenta reaccionar · Entonces recibe 409 AP-CU154-01")
    void borradoNoSeReacciona() {
        UUID cliente = usuario();
        UUID atencion = usuario();
        UUID c = conversacion(cliente, atencion);
        UUID m = enviarTexto(c, atencion, "me equivoque");
        dslFixtura.execute("UPDATE conversaciones.mensaje_chat SET borrado_para_todos_en = now() WHERE id = ?", m);

        assertThatThrownBy(() -> cu154.reaccionar(c, m, "ME_GUSTA", como(cliente)))
                .isInstanceOf(ErroresDelChat.Conflicto.class)
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU154-01"));
        assertThat(eventos(c, "REACCION")).isZero();
    }

    @Test
    @DisplayName(
            "Dado un participante sin reacción en un mensaje · Cuando quita la reacción · Entonces recibe 204 y no se"
                    + " emite ningún evento")
    void quitarSinReaccion() {
        UUID cliente = usuario();
        UUID atencion = usuario();
        UUID c = conversacion(cliente, atencion);
        UUID m = enviarTexto(c, atencion, "hola");
        long version = contar("SELECT ultima_version FROM conversaciones.conversacion WHERE id = ?", c);

        cu154.quitar(c, m, como(cliente));

        assertThat(eventos(c, "REACCION")).isZero();
        assertThat(contar("SELECT ultima_version FROM conversaciones.conversacion WHERE id = ?", c))
                .isEqualTo((int) version);
        cu154.reaccionar(c, m, "ME_ENCANTA", como(cliente));
        cu154.quitar(c, m, como(cliente));
        assertThat(eventos(c, "REACCION")).as("poner y quitar: dos eventos").isEqualTo(2);
    }

    @Test
    @DisplayName(
            "rechaza reaccionar en una conversacion bloqueada (AP-CU154-02) y a un mensaje de sistema (AP-CU154-01)")
    void bloqueadaYSistema() {
        UUID cliente = usuario();
        UUID atencion = usuario();
        UUID c = conversacion(cliente, atencion);
        UUID m = enviarTexto(c, atencion, "hola");
        dslFixtura.execute("UPDATE conversaciones.conversacion SET bloqueada_por_cliente_en = now() WHERE id = ?", c);
        assertThatThrownBy(() -> cu154.reaccionar(c, m, "ME_GUSTA", como(atencion)))
                .isInstanceOf(ErroresDelChat.Conflicto.class)
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU154-02"));

        UUID socio = socios.socio("Socio", null);
        UUID otroCliente = usuario();
        var conContexto = cu151.iniciar(socio, socios.producto(socio), como(otroCliente));
        UUID sistema = cu152.listar(conContexto.conversacionId(), null, null, 5, como(otroCliente))
                .elementos()
                .getFirst()
                .mensajeId();
        assertThatThrownBy(() -> cu154.reaccionar(conContexto.conversacionId(), sistema, "ME_GUSTA", como(otroCliente)))
                .isInstanceOf(ErroresDelChat.Conflicto.class)
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU154-01"));
    }

    @Test
    @DisplayName("rechaza quitar la reaccion de otra persona de la misma conversacion: cada quien quita solo la suya")
    void nadieQuitaLaAjena() {
        UUID cliente = usuario();
        UUID atencion = usuario();
        UUID c = conversacion(cliente, atencion);
        UUID m = enviarTexto(c, atencion, "hola");
        String deQuien =
                "SELECT count(*) FROM conversaciones.reaccion_chat WHERE mensaje_chat_id = ? AND usuario_id = ?";
        cu154.reaccionar(c, m, "ME_GUSTA", como(cliente));

        cu154.quitar(c, m, como(atencion));
        assertThat(contar(deQuien, m, cliente))
                .as("sin reaccion propia no toca la ajena")
                .isEqualTo(1);
        assertThat(eventos(c, "REACCION")).isEqualTo(1);

        cu154.reaccionar(c, m, "GRACIAS", como(atencion));
        cu154.quitar(c, m, como(atencion));
        assertThat(contar(deQuien, m, cliente)).as("con las dos puestas").isEqualTo(1);
        assertThat(contar(deQuien, m, atencion)).isZero();
        assertThat(eventos(c, "REACCION"))
                .as("poner y quitar quedan en el feed")
                .isEqualTo(3);

        assertThatThrownBy(() -> cu154.quitar(c, m, como(usuario()))).isInstanceOf(ErroresDelChat.NoEncontrado.class);
        assertThat(contar(deQuien, m, cliente)).as("un extrano").isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza que crezca lo que el servicio puede borrar: hoy, solo la reaccion")
    void loUnicoQueSePuedeBorrar() {
        assertThat(dslFixtura
                        .fetch(
                                """
                                SELECT n.nspname || '.' || c.relname
                                FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
                                WHERE c.relkind IN ('r', 'p') AND n.nspname NOT IN ('pg_catalog', 'information_schema')
                                  AND has_table_privilege('svc_conversaciones', c.oid, 'DELETE, TRUNCATE')
                                """)
                        .map(r -> r.get(0, String.class)))
                .as("sumar una tabla se decide en BORRABLES (scripts/generar_ddl.py)")
                .containsExactly("conversaciones.reaccion_chat");
    }

    @Test
    @DisplayName("rechaza una segunda reaccion de la misma persona en la base (R-CHT-03) y la de un extrano con 404")
    void unicidadEnLaBase() {
        UUID cliente = usuario();
        UUID atencion = usuario();
        UUID c = conversacion(cliente, atencion);
        UUID m = enviarTexto(c, atencion, "hola");
        cu154.reaccionar(c, m, "ME_GUSTA", como(cliente));

        assertThatThrownBy(() -> dslFixtura.execute(
                        """
                        INSERT INTO conversaciones.reaccion_chat (id, mensaje_chat_id, usuario_id, reaccion, creada_en)
                        VALUES (gen_random_uuid(), ?, ?, 'GRACIAS', now())""",
                        m,
                        cliente))
                .hasMessageContaining("uq_reaccion_chat_mensaje_chat_id_usuario_id");
        assertThatThrownBy(() -> cu154.reaccionar(c, m, "ME_GUSTA", como(usuario())))
                .isInstanceOf(ErroresDelChat.NoEncontrado.class);
    }
}
