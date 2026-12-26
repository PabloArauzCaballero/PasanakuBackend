package bo.aportaya.conversaciones.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.conversaciones.aplicacion.EnvioDeMensajes.MensajeAEnviar;
import bo.aportaya.conversaciones.aplicacion.chat.CU152Adjuntos.ArchivoSubido;
import bo.aportaya.conversaciones.dominio.RolDeSocio;
import bo.aportaya.conversaciones.dominio.chat.ErroresDelChat;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-152 · adjuntos contra PostgreSQL real; MinIO es el doble declarado {@link AlmacenDeEnsayo} (L1-A5). Los bytes son
 * SINTETICOS con la firma de cada formato.
 */
class CU152AdjuntosTest extends BaseDelChat {

    static final long MB = 1024L * 1024L;

    static byte[] jpeg(long bytes) {
        byte[] b = new byte[(int) bytes];
        b[0] = (byte) 0xFF;
        b[1] = (byte) 0xD8;
        b[2] = (byte) 0xFF;
        return b;
    }

    static byte[] ogg(long bytes) {
        byte[] b = new byte[(int) bytes];
        System.arraycopy("OggS".getBytes(StandardCharsets.US_ASCII), 0, b, 0, 4);
        return b;
    }

    static ArchivoSubido archivo(byte[] b) {
        return new ArchivoSubido(b.length, b);
    }

    private int adjuntosDe(UUID conversacion) {
        return contar("SELECT count(*) FROM conversaciones.adjunto_chat WHERE conversacion_id = ?", conversacion);
    }

    @Test
    @DisplayName("Dado un archivo ejecutable renombrado como foto · Cuando la persona lo sube como adjunto · Entonces"
            + " recibe 422 AP-CU152-03 y no se guarda nada")
    void ejecutableRenombrado() {
        UUID cliente = usuario();
        UUID conversacion = conversacion(cliente, usuario());
        byte[] exe = new byte[2048];
        exe[0] = 'M';
        exe[1] = 'Z';

        assertThatThrownBy(() -> cuAdjuntos.subir(conversacion, archivo(exe), null, como(cliente)))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU152-03"));
        assertThat(adjuntosDe(conversacion)).isZero();
        assertThat(almacen.objetos).isEmpty();
    }

    @Test
    @DisplayName("rechaza una imagen de mas de 10 MB y un audio de mas de 5 MB o 5 minutos (AP-CU152-03); los topes"
            + " exactos entran")
    void topes() {
        UUID cliente = usuario();
        UUID conversacion = conversacion(cliente, usuario());

        assertThat(cuAdjuntos
                        .subir(conversacion, archivo(jpeg(10 * MB)), null, como(cliente))
                        .tipoDetectado())
                .isEqualTo("image/jpeg");
        var audio = cuAdjuntos.subir(conversacion, archivo(ogg(5 * MB)), 300_000, como(cliente));
        assertThat(audio.tipoDetectado()).isEqualTo("audio/ogg");
        assertThat(audio.duracionMs()).isEqualTo(300_000);
        for (var malo : new Runnable[] {
            () -> cuAdjuntos.subir(conversacion, archivo(jpeg(10 * MB + 1)), null, como(cliente)),
            () -> cuAdjuntos.subir(conversacion, archivo(ogg(5 * MB + 1)), null, como(cliente)),
            () -> cuAdjuntos.subir(conversacion, archivo(ogg(1024)), 300_001, como(cliente))
        }) {
            assertThatThrownBy(malo::run).isInstanceOf(ErrorDeNegocio.class).satisfies(e -> assertThat(codigo(e))
                    .isEqualTo("AP-CU152-03"));
        }
        assertThat(adjuntosDe(conversacion)).isEqualTo(2);
    }

    @Test
    @DisplayName("rechaza con 503 AP-CU152-07 si el almacen no responde, sin fila de adjunto")
    void almacenCaido() {
        UUID cliente = usuario();
        UUID conversacion = conversacion(cliente, usuario());
        almacen.caer();

        assertThatThrownBy(() -> cuAdjuntos.subir(conversacion, archivo(jpeg(4096)), null, como(cliente)))
                .isInstanceOf(ErroresDelChat.NoDisponible.class)
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU152-07"));
        assertThat(adjuntosDe(conversacion)).isZero();
    }

    @Test
    @DisplayName("rechaza atar un adjunto dos veces o de otra persona (AP-CU152-06, R-CHT-05)")
    void adjuntoAtadoUnaVez() {
        UUID cliente = usuario();
        UUID atencion = usuario();
        UUID conversacion = conversacion(cliente, atencion);
        UUID foto = cuAdjuntos
                .subir(conversacion, archivo(jpeg(4096)), null, como(cliente))
                .adjuntoId();
        var conFoto = new MensajeAEnviar(UUID.randomUUID(), "IMAGEN", "el pan", foto, null, null, null);

        var enviado = cu152.enviarComo(conversacion, conFoto, como(cliente));
        assertThat(enviado.adjunto().estado()).isEqualTo("ADJUNTO");
        assertThat(enviado.texto()).isEqualTo("el pan");

        var otraVez = new MensajeAEnviar(UUID.randomUUID(), "IMAGEN", null, foto, null, null, null);
        assertThatThrownBy(() -> cu152.enviarComo(conversacion, otraVez, como(cliente)))
                .isInstanceOf(ErroresDelChat.Conflicto.class)
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU152-06"));
        UUID ajena = cuAdjuntos
                .subir(conversacion, archivo(jpeg(4096)), null, como(cliente))
                .adjuntoId();
        var deOtro = new MensajeAEnviar(UUID.randomUUID(), "IMAGEN", null, ajena, null, null, null);
        assertThatThrownBy(() -> cu152.enviarComo(conversacion, deOtro, como(atencion)))
                .isInstanceOf(ErroresDelChat.Conflicto.class)
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU152-06"));
        var audioComoFoto = new MensajeAEnviar(
                UUID.randomUUID(),
                "AUDIO",
                null,
                cuAdjuntos
                        .subir(conversacion, archivo(jpeg(4096)), null, como(cliente))
                        .adjuntoId(),
                null,
                null,
                null);
        assertThatThrownBy(() -> cu152.enviarComo(conversacion, audioComoFoto, como(cliente)))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU152-02"));
        assertThatThrownBy(() -> dslFixtura.execute(
                        "UPDATE conversaciones.adjunto_chat SET mensaje_chat_id = gen_random_uuid() WHERE id = ?",
                        foto))
                .hasMessageContaining("R-CHT-05");
    }

    @Test
    @DisplayName("rechaza al extrano y al adjunto de otra conversacion; al participante le da los bytes, con rastro")
    void contenido() {
        UUID cliente = usuario();
        UUID atencion = usuario();
        UUID conversacion = conversacion(cliente, atencion);
        UUID otra = conversacion(cliente, usuario());
        byte[] original = jpeg(4096);
        UUID foto = cuAdjuntos
                .subir(conversacion, archivo(original), null, como(cliente))
                .adjuntoId();
        assertThatThrownBy(() -> cuAdjuntos.contenido(conversacion, foto, "203.0.113.7", como(atencion)))
                .as("subida y todavia no enviada: solo la ve quien la subio")
                .isInstanceOf(ErroresDelChat.NoEncontrado.class);
        cu152.enviarComo(
                conversacion,
                new MensajeAEnviar(UUID.randomUUID(), "IMAGEN", null, foto, null, null, null),
                como(cliente));

        var c = cuAdjuntos.contenido(conversacion, foto, "203.0.113.7", como(atencion));

        assertThat(c.datos()).hasBinaryContent(original);
        assertThat(c.tipo()).isEqualTo("image/jpeg");
        assertThat(contar(
                        "SELECT count(*) FROM comun.registro_acceso_datos WHERE usuario_consultor_id = ? AND justificacion = ?",
                        atencion,
                        "verAdjunto " + foto))
                .isEqualTo(1);
        assertThatThrownBy(() -> cuAdjuntos.contenido(conversacion, foto, "203.0.113.8", como(usuario())))
                .isInstanceOf(ErroresDelChat.NoEncontrado.class);
        assertThatThrownBy(() -> cuAdjuntos.contenido(otra, foto, "203.0.113.8", como(cliente)))
                .isInstanceOf(ErroresDelChat.NoEncontrado.class);
        almacen.caer();
        assertThatThrownBy(() -> cuAdjuntos.contenido(conversacion, foto, "203.0.113.8", como(cliente)))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU152-07"));
    }

    @Test
    @DisplayName(
            "rechaza con 404 a quien atiende OTRO negocio, tambien desde su propio chat, y a quien en este solo vende")
    void contenidoDeOtroNegocio() {
        UUID cliente = usuario();
        UUID conversacion = conversacion(cliente, usuario());
        UUID deOtroNegocio = usuario();
        UUID suChat = conversacion(usuario(), deOtroNegocio);
        UUID vendedor = usuario();
        UUID socio = dslFixtura
                .fetchOne("SELECT socio_comercial_id FROM conversaciones.conversacion WHERE id = ?", conversacion)
                .get(0, UUID.class);
        miembro(socio, vendedor, RolDeSocio.VENTAS, true);
        UUID foto = cuAdjuntos
                .subir(conversacion, archivo(jpeg(4096)), null, como(cliente))
                .adjuntoId();
        cu152.enviarComo(
                conversacion,
                new MensajeAEnviar(UUID.randomUUID(), "IMAGEN", null, foto, null, null, null),
                como(cliente));

        for (UUID ajeno : java.util.List.of(deOtroNegocio, vendedor)) {
            assertThatThrownBy(() -> cuAdjuntos.contenido(conversacion, foto, "203.0.113.8", como(ajeno)))
                    .isInstanceOf(ErroresDelChat.NoEncontrado.class);
        }
        assertThatThrownBy(() -> cuAdjuntos.contenido(suChat, foto, "203.0.113.8", como(deOtroNegocio)))
                .isInstanceOf(ErroresDelChat.NoEncontrado.class);
        assertThat(contar(
                        "SELECT count(*) FROM comun.registro_acceso_datos WHERE justificacion = ?",
                        "verAdjunto " + foto))
                .as("nadie la leyo")
                .isZero();
    }

    @Test
    @DisplayName("rechaza al extrano en verAdjunto con 404; al participante le da una URL de 5 minutos con rastro")
    void verConRastro() {
        UUID cliente = usuario();
        UUID atencion = usuario();
        UUID conversacion = conversacion(cliente, atencion);
        UUID foto = cuAdjuntos
                .subir(conversacion, archivo(jpeg(4096)), null, como(cliente))
                .adjuntoId();
        cu152.enviarComo(
                conversacion,
                new MensajeAEnviar(UUID.randomUUID(), "IMAGEN", null, foto, null, null, null),
                como(cliente));

        var url = cuAdjuntos.ver(conversacion, foto, "203.0.113.7", como(atencion));

        assertThat(url.url())
                .startsWith("https://archivos.ejemplo.invalid/chat/")
                .endsWith("?vence=300");
        assertThat(url.venceEn()).isEqualTo(ahora().plusMinutes(5));
        assertThat(contar(
                        """
                        SELECT count(*) FROM comun.registro_acceso_datos WHERE usuario_consultor_id = ?
                        AND usuario_afectado_id = ? AND operacion = 'LECTURA' AND justificacion LIKE ?""",
                        atencion,
                        cliente,
                        "verAdjunto " + foto))
                .isEqualTo(1);
        assertThatThrownBy(() -> cuAdjuntos.ver(conversacion, foto, "203.0.113.8", como(usuario())))
                .isInstanceOf(ErroresDelChat.NoEncontrado.class);
        assertThat(contar(
                        """
                        SELECT count(*) FROM conversaciones.adjunto_chat WHERE id = ? AND length(hash_archivo) = 64
                        AND clave_objeto LIKE 's3://chat/%'""",
                        foto))
                .as("clave opaca del ambito CHAT y SHA-256")
                .isEqualTo(1);
    }
}
