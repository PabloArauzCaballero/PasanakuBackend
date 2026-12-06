package bo.aportaya.conversaciones.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.conversaciones.aplicacion.EnvioDeMensajes.MensajeAEnviar;
import bo.aportaya.conversaciones.aplicacion.chat.CU152Adjuntos.ArchivoSubido;
import bo.aportaya.conversaciones.dominio.RolDeSocio;
import bo.aportaya.conversaciones.dominio.chat.ErroresDelChat;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-157 y la retencion contra PostgreSQL real; el reloj de la aplicacion se mueve a mano. */
class CU157BorrarMensajeTest extends BaseDelChat {

    @Test
    @DisplayName(
            "Dado un mensaje del cliente enviado hace 61 minutos · Cuando el cliente lo borra para todos · Entonces"
                    + " recibe 409 AP-CU157-01 y el mensaje sigue visible")
    void fueraDeLaVentana() {
        UUID cliente = usuario();
        UUID atencion = usuario();
        UUID c = conversacion(cliente, atencion);
        UUID m = enviarTexto(c, cliente, "lo pense mejor");
        reloj.avanzar(Duration.ofMinutes(61));

        assertThatThrownBy(() -> cu157.borrar(c, m, "PARA_TODOS", como(cliente)))
                .isInstanceOf(ErroresDelChat.Conflicto.class)
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU157-01"));
        var visto = cu152.listar(c, null, null, 5, como(atencion)).elementos().getLast();
        assertThat(visto.estado()).isEqualTo("VISIBLE");
        assertThat(visto.texto()).isEqualTo("lo pense mejor");
    }

    @Test
    @DisplayName("Dado un mensaje del socio · Cuando el cliente lo borra para todos · Entonces recibe 422 AP-CU157-02")
    void soloElAutor() {
        UUID cliente = usuario();
        UUID atencion = usuario();
        UUID c = conversacion(cliente, atencion);
        UUID m = enviarTexto(c, atencion, "del socio");

        assertThatThrownBy(() -> cu157.borrar(c, m, "PARA_TODOS", como(cliente)))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU157-02"));
        cu157.borrar(c, m, "PARA_MI", como(cliente));
        cu157.borrar(c, m, "PARA_MI", como(cliente));
        assertThat(cu152.listar(c, null, null, 5, como(cliente)).elementos())
                .as("oculto para mi")
                .isEmpty();
        assertThat(cu152.listar(c, null, null, 5, como(atencion)).elementos())
                .as("el socio lo sigue viendo")
                .hasSize(1);
        assertThat(contar("SELECT count(*) FROM conversaciones.mensaje_oculto WHERE mensaje_chat_id = ?", m))
                .isEqualTo(1);
        assertThat(eventos(c, "MENSAJE_BORRADO"))
                .as("borrar para mi no avisa al otro lado")
                .isZero();
    }

    @Test
    @DisplayName(
            "Dado un mensaje del cliente enviado hace 10 minutos · Cuando el cliente lo borra para todos dos veces ·"
                    + " Entonces el socio ve Mensaje eliminado y se emitió un solo evento MENSAJE_BORRADO")
    void borradoUnaVez() {
        UUID cliente = usuario();
        UUID atencion = usuario();
        UUID c = conversacion(cliente, atencion);
        UUID m = enviarTexto(c, cliente, "numero equivocado");
        reloj.avanzar(Duration.ofMinutes(10));

        cu157.borrar(c, m, "PARA_TODOS", como(cliente));
        cu157.borrar(c, m, "PARA_TODOS", como(cliente));

        var visto = cu152.listar(c, null, null, 5, como(atencion)).elementos().getLast();
        assertThat(visto.estado()).isEqualTo("BORRADO_PARA_TODOS");
        assertThat(visto.texto()).isNull();
        assertThat(eventos(c, "MENSAJE_BORRADO")).isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*) FROM conversaciones.mensaje_chat WHERE id = ? AND texto = 'numero equivocado'",
                        m))
                .as("el contenido se conserva para disputas (R-CHT-01)")
                .isEqualTo(1);
    }

    @Test
    @DisplayName("Dado un mensaje con la retención vencida · Cuando corre el trabajo de retención · Entonces el mensaje"
            + " queda sin contenido y su fila se conserva")
    void retencion() {
        UUID cliente = usuario();
        UUID atencion = usuario();
        reloj.fijar(Instant.now().minus(Duration.ofDays(731)));
        UUID c = conversacion(cliente, atencion);
        UUID viejo = enviarTexto(c, cliente, "mensaje de hace dos anos");
        UUID foto = cuAdjuntos
                .subir(
                        c,
                        new ArchivoSubido(4, new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0}),
                        null,
                        como(cliente))
                .adjuntoId();
        cu152.enviarComo(
                c, new MensajeAEnviar(UUID.randomUUID(), "IMAGEN", null, foto, null, null, null), como(cliente));
        UUID abandonado = cuAdjuntos
                .subir(
                        c,
                        new ArchivoSubido(4, new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0}),
                        null,
                        como(cliente))
                .adjuntoId();
        UUID enDisputa = enviarTexto(c, atencion, "mensaje denunciado");
        dslFixtura.execute(
                """
                INSERT INTO conversaciones.denuncia_mensaje (id, mensaje_chat_id, denunciada_por, motivo, estado,
                creada_en) VALUES (gen_random_uuid(), ?, ?, 'ACOSO', 'ABIERTA', now())""",
                enDisputa,
                cliente);
        dslFixtura.execute(
                "UPDATE conversaciones.mensaje_chat SET estado_moderacion = 'EN_REVISION' WHERE id = ?", enDisputa);
        reloj.fijar(Instant.now());
        UUID nuevo = enviarTexto(c, cliente, "mensaje de hoy");

        var resultado = retencion.correr();

        assertThat(resultado.purgados()).isGreaterThanOrEqualTo(2);
        assertThat(contar(
                        """
                        SELECT count(*) FROM conversaciones.mensaje_chat WHERE id = ? AND texto IS NULL
                        AND contenido_purgado_en IS NOT NULL""",
                        viejo))
                .isEqualTo(1);
        assertThat(cu152.listar(c, null, null, 10, como(atencion))
                        .elementos()
                        .getFirst()
                        .estado())
                .isEqualTo("PURGADO");
        assertThat(contar(
                        "SELECT count(*) FROM conversaciones.mensaje_chat WHERE id = ? AND texto IS NOT NULL",
                        enDisputa))
                .as("con denuncia abierta no se purga (R-CHT-01, D16)")
                .isEqualTo(1);
        assertThat(contar("SELECT count(*) FROM conversaciones.mensaje_chat WHERE id = ? AND texto IS NOT NULL", nuevo))
                .isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*) FROM conversaciones.adjunto_chat WHERE id IN (?, ?) AND estado = 'DE_BAJA'",
                        foto,
                        abandonado))
                .as("el de un mensaje purgado y el PENDIENTE abandonado")
                .isEqualTo(2);
        assertThat(almacen.deBaja).hasSize(2);
        assertThat(retencion.correr().purgados())
                .as("la segunda corrida no hace nada")
                .isZero();
    }

    @Test
    @DisplayName(
            "rechaza borrar para todos un mensaje en revision (AP-CU157-03) y vaciar contenido no vencido (R-CHT-01)")
    void enRevision() {
        UUID cliente = usuario();
        UUID c = conversacion(cliente, usuario());
        UUID m = enviarTexto(c, cliente, "en revision");
        dslFixtura.execute("UPDATE conversaciones.mensaje_chat SET estado_moderacion = 'EN_REVISION' WHERE id = ?", m);

        assertThatThrownBy(() -> cu157.borrar(c, m, "PARA_TODOS", como(cliente)))
                .isInstanceOf(ErroresDelChat.Conflicto.class)
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU157-03"));
        assertThatThrownBy(() -> dslFixtura.execute(
                        "UPDATE conversaciones.mensaje_chat SET texto = NULL, contenido_purgado_en = now() WHERE id = ?",
                        m))
                .hasMessageContaining("R-CHT-01");
    }

    @Test
    @DisplayName("rechaza con 404 que un cliente ajeno o un miembro VENTAS borre PARA_MI o PARA_TODOS: ninguna fila"
            + " en mensaje_oculto (R0 H-5)")
    void ajenosNoBorran() {
        UUID cliente = usuario();
        UUID atencion = usuario();
        UUID ventas = usuario();
        UUID ajeno = usuario();
        UUID socio = socios.socio("Socio con ventas", null);
        miembro(socio, atencion, RolDeSocio.ATENCION, true);
        miembro(socio, ventas, RolDeSocio.VENTAS, true);
        UUID c = cu151.iniciar(socio, null, como(cliente)).conversacionId();
        UUID m = enviarTexto(c, atencion, "mensaje del socio");

        for (UUID quien : new UUID[] {ajeno, ventas}) {
            for (String alcance : new String[] {"PARA_MI", "PARA_TODOS"}) {
                assertThatThrownBy(() -> cu157.borrar(c, m, alcance, como(quien)))
                        .as(alcance)
                        .isInstanceOf(ErroresDelChat.NoEncontrado.class);
            }
        }
        assertThat(contar("SELECT count(*) FROM conversaciones.mensaje_oculto WHERE mensaje_chat_id = ?", m))
                .isZero();
        assertThat(contar(
                        "SELECT count(*) FROM conversaciones.mensaje_chat WHERE id = ? AND borrado_para_todos_en IS NULL",
                        m))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza purgar un vencido con una denuncia que llegó tarde: false, sin abortar la corrida (R0 H-8)")
    void purgaConDenunciaQueLlegaTarde() {
        UUID cliente = usuario();
        UUID atencion = usuario();
        reloj.fijar(Instant.now().minus(Duration.ofDays(731)));
        UUID c = conversacion(cliente, atencion);
        UUID visible = enviarTexto(c, atencion, "vencido con denuncia abierta");
        UUID enRevision = enviarTexto(c, atencion, "vencido en revision");
        reloj.fijar(Instant.now());
        for (UUID m : new UUID[] {visible, enRevision}) {
            dslFixtura.execute(
                    """
                    INSERT INTO conversaciones.denuncia_mensaje (id, mensaje_chat_id, denunciada_por, motivo, estado,
                    creada_en) VALUES (gen_random_uuid(), ?, ?, 'ACOSO', 'ABIERTA', now())""",
                    m,
                    cliente);
        }
        dslFixtura.execute(
                "UPDATE conversaciones.mensaje_chat SET estado_moderacion = 'EN_REVISION' WHERE id = ?", enRevision);

        for (UUID m : new UUID[] {visible, enRevision}) {
            boolean purgado = tx.ejecutar(como(cliente), dsl -> mensajes.purgar(dsl, m, ahora()));
            assertThat(purgado)
                    .as("precondicion en la escritura: 0 filas, sin la excepcion R-CHT-01")
                    .isFalse();
        }
        assertThat(contar(
                        """
                        SELECT count(*) FROM conversaciones.mensaje_chat WHERE id IN (?, ?) AND texto IS NOT NULL
                        AND contenido_purgado_en IS NULL""",
                        visible,
                        enRevision))
                .isEqualTo(2);
    }
}
