package bo.aportaya.conversaciones.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.conversaciones.aplicacion.EnvioDeMensajes.MensajeAEnviar;
import bo.aportaya.conversaciones.dominio.chat.ErroresDelChat;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-152 (texto y ubicacion) contra PostgreSQL real: idempotencia, secuencia sin huecos, bloqueo y R-CHT-01/02. */
class CU152EnviarMensajeTest extends BaseDelChat {

    @Test
    @DisplayName(
            "Dado un cliente en su conversación con un socio · Cuando envía un texto dos veces con el mismo idCliente"
                    + " · Entonces existe un solo mensaje y las dos respuestas traen el mismo mensajeId")
    void reintentoIdempotente() {
        UUID cliente = usuario();
        UUID conversacion = conversacion(cliente, usuario());
        var m = texto("hola, ¿tienen pan integral?");

        var primero = cu152.enviarComo(conversacion, m, como(cliente));
        var segundo = cu152.enviarComo(conversacion, m, como(cliente));

        assertThat(primero.repetido()).isFalse();
        assertThat(segundo.repetido()).isTrue();
        assertThat(segundo.mensajeId()).isEqualTo(primero.mensajeId());
        assertThat(segundo.secuencia()).isEqualTo(primero.secuencia()).isEqualTo(1);
        assertThat(segundo.idCliente()).isEqualTo(m.idCliente());
        assertThat(contar("SELECT count(*) FROM conversaciones.mensaje_chat WHERE conversacion_id = ?", conversacion))
                .isEqualTo(1);
        assertThat(contar(
                        """
                        SELECT count(*) FROM conversaciones.evento_conversacion WHERE conversacion_id = ?
                        AND tipo = 'MENSAJE_NUEVO'""",
                        conversacion))
                .isEqualTo(1);
        assertThat(contar(
                        """
                        SELECT count(*) FROM conversaciones.evento_dominio WHERE agregado_id = ? AND tipo IN
                        ('conversaciones.evento_publicado', 'conversaciones.mensaje_recibido')""",
                        conversacion))
                .as("un evento_publicado y un mensaje_recibido, una sola vez")
                .isEqualTo(2);
    }

    @Test
    @DisplayName(
            "Dados dos envíos simultáneos en la misma conversación · Cuando el sistema los guarda · Entonces reciben"
                    + " las secuencias consecutivas sin huecos")
    void concurrentes() throws Exception {
        UUID cliente = usuario();
        UUID atencion = usuario();
        UUID conversacion = conversacion(cliente, atencion);
        var listos = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(2);
        List<Callable<Long>> envios = new ArrayList<>();
        for (UUID autor : List.of(cliente, atencion)) {
            envios.add(() -> {
                listos.await();
                return cu152.enviarComo(conversacion, texto("simultaneo"), como(autor))
                        .secuencia();
            });
        }
        var futuros = envios.stream().map(pool::submit).toList();
        listos.countDown();
        List<Long> secuencias = new ArrayList<>();
        for (var f : futuros) {
            secuencias.add(f.get());
        }
        pool.shutdown();

        assertThat(secuencias).containsExactlyInAnyOrder(1L, 2L);
        assertThat(contar("SELECT ultima_secuencia FROM conversaciones.conversacion WHERE id = ?", conversacion))
                .isEqualTo(2);
        assertThat(contar(
                        "SELECT count(DISTINCT version) FROM conversaciones.evento_conversacion WHERE conversacion_id = ?",
                        conversacion))
                .isEqualTo(2);
    }

    @Test
    @DisplayName(
            "Dada una conversación bloqueada por el socio · Cuando el cliente envía un mensaje · Entonces recibe 409"
                    + " AP-CU152-01")
    void bloqueada() {
        UUID cliente = usuario();
        UUID conversacion = conversacion(cliente, usuario());
        dslFixtura.execute(
                "UPDATE conversaciones.conversacion SET bloqueada_por_socio_en = now() WHERE id = ?", conversacion);

        assertThatThrownBy(() -> cu152.enviarComo(conversacion, texto("¿sigue ahi?"), como(cliente)))
                .isInstanceOf(ErroresDelChat.Conflicto.class)
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU152-01"));
        assertThat(contar("SELECT count(*) FROM conversaciones.mensaje_chat WHERE conversacion_id = ?", conversacion))
                .isZero();
    }

    @Test
    @DisplayName("rechaza el contenido incoherente con su tipo (AP-CU152-02, R-CHT-02) sin escribir nada")
    void incoherente() {
        UUID cliente = usuario();
        UUID conversacion = conversacion(cliente, usuario());
        var sinTexto = new MensajeAEnviar(UUID.randomUUID(), "TEXTO", "   ", null, null, null, null);
        var fueraDeRango = new MensajeAEnviar(
                UUID.randomUUID(), "UBICACION", null, null, new BigDecimal("91"), new BigDecimal("-63.18"), null);
        var demasiadosDecimales = new MensajeAEnviar(
                UUID.randomUUID(),
                "UBICACION",
                null,
                null,
                new BigDecimal("-17.783331"),
                new BigDecimal("-63.18"),
                null);
        var adjuntoEnTexto =
                new MensajeAEnviar(UUID.randomUUID(), "TEXTO", "hola", UUID.randomUUID(), null, null, null);
        var sistema = new MensajeAEnviar(UUID.randomUUID(), "SISTEMA", "falso", null, null, null, null);

        for (var m : List.of(sinTexto, fueraDeRango, demasiadosDecimales, adjuntoEnTexto, sistema)) {
            assertThatThrownBy(() -> cu152.enviarComo(conversacion, m, como(cliente)))
                    .isInstanceOf(ErrorDeNegocio.class)
                    .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU152-02"));
        }
        assertThat(contar("SELECT count(*) FROM conversaciones.mensaje_chat WHERE conversacion_id = ?", conversacion))
                .isZero();
        assertThatThrownBy(() -> dslFixtura.execute(
                        """
                        INSERT INTO conversaciones.mensaje_chat (id, conversacion_id, secuencia, autor_id, lado,
                        id_cliente, tipo, texto, latitud, estado_moderacion, retener_hasta, enviado_en)
                        VALUES (gen_random_uuid(), ?, 9, ?, 'CLIENTE', gen_random_uuid(), 'TEXTO', 'x', 1,
                        'VISIBLE', now() + interval '1 day', now())""",
                        conversacion,
                        cliente))
                .as("R-CHT-02 tambien en la base")
                .hasMessageContaining("ck_mensaje_chat_contenido");
    }

    @Test
    @DisplayName("rechaza un idCliente que ya identifica un mensaje propio en otra conversacion (AP-CU152-04)")
    void idClienteDeOtra() {
        UUID cliente = usuario();
        UUID una = conversacion(cliente, usuario());
        UUID otra = conversacion(cliente, usuario());
        var m = texto("mismo id");
        cu152.enviarComo(una, m, como(cliente));

        assertThatThrownBy(() -> cu152.enviarComo(otra, m, como(cliente)))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU152-04"));
    }

    @Test
    @DisplayName("rechaza editar el contenido de un mensaje en la base (R-CHT-01)")
    void contenidoInmutable() {
        UUID cliente = usuario();
        UUID conversacion = conversacion(cliente, usuario());
        UUID mensaje = enviarTexto(conversacion, cliente, "original");

        assertThatThrownBy(() -> dslFixtura.execute(
                        "UPDATE conversaciones.mensaje_chat SET texto = 'editado' WHERE id = ?", mensaje))
                .hasMessageContaining("R-CHT-01");
    }

    @Test
    @DisplayName("rechaza enviar o listar en una conversacion ajena con 404 (BOLA)")
    void ajena() {
        UUID conversacion = conversacion(usuario(), usuario());
        UUID extrano = usuario();
        assertThatThrownBy(() -> cu152.enviarComo(conversacion, texto("hola"), como(extrano)))
                .isInstanceOf(ErroresDelChat.NoEncontrado.class);
        assertThatThrownBy(() -> cu152.listar(conversacion, null, null, 20, como(extrano)))
                .isInstanceOf(ErroresDelChat.NoEncontrado.class);
    }

    @Test
    @DisplayName("concurrencia: el mismo idCliente en dos conversaciones a la vez → uno se guarda y el otro recibe 422"
            + " AP-CU152-04, nunca la violacion cruda del indice unico (R0 H-7)")
    void mismoIdClienteEnDosConversacionesALaVez() throws Exception {
        UUID cliente = usuario();
        UUID a = conversacion(cliente, usuario());
        UUID b = conversacion(cliente, usuario());
        var m = texto("mismo idCliente");

        for (int intento = 0; intento < 5; intento++) {
            var mensaje = intento == 0 ? m : texto("intento " + intento);
            var resultados = CU152LimiteConcurrenteTest.enParalelo(
                    2, i -> () -> cu152.enviarComo(i == 0 ? a : b, mensaje, como(cliente)));

            assertThat(CU152LimiteConcurrenteTest.aceptados(resultados)).isEqualTo(1);
            assertThat(resultados)
                    .filteredOn(r -> r instanceof Throwable)
                    .singleElement()
                    .satisfies(e -> assertThat(codigo((Throwable) e)).isEqualTo("AP-CU152-04"));
        }
    }
}
