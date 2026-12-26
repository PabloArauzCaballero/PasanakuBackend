package bo.aportaya.conversaciones.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.conversaciones.aplicacion.EnvioDeMensajes.MensajeAEnviar;
import bo.aportaya.conversaciones.aplicacion.chat.CU152Adjuntos;
import bo.aportaya.conversaciones.aplicacion.chat.CU152Adjuntos.ArchivoSubido;
import bo.aportaya.conversaciones.dominio.chat.ErroresDelChat;
import bo.aportaya.conversaciones.infraestructura.chat.RastroDeLecturas;
import bo.aportaya.plataforma.archivos.AlmacenS3Adaptador;
import bo.aportaya.plataforma.archivos.AmbitoArchivo;
import bo.aportaya.plataforma.archivos.ClaveObjeto;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-152 · adjuntos contra un MinIO REAL (Testcontainers, {@link MinioDePrueba}) y PostgreSQL real: el adaptador es el de
 * produccion ({@link AlmacenS3Adaptador}), no el doble. Tres niveles (regla 65): correcto y limite (por debajo, en el
 * tope y por encima de 10 MB de imagen y 5 MB de audio), invalido (ejecutable renombrado, almacen inalcanzable). Los
 * bytes son SINTETICOS (firma del formato + relleno determinista), para que el SHA-256 compare contenido y no ceros.
 */
class CU152AdjuntosMinioRealTest extends BaseDelChat {

    private static final long MB = 1024L * 1024L;
    private static final HttpClient HTTP = HttpClient.newHttpClient();

    private AlmacenS3Adaptador minio;

    private static byte[] relleno(long bytes, byte[] firma) {
        byte[] b = new byte[(int) bytes];
        for (int i = 0; i < b.length; i++) {
            b[i] = (byte) ((i * 2654435761L) >>> 13); // determinista y no uniforme: el hash compara contenido real
        }
        System.arraycopy(firma, 0, b, 0, firma.length);
        return b;
    }

    private static byte[] jpeg(long bytes) {
        return relleno(bytes, new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF});
    }

    private static byte[] ogg(long bytes) {
        return relleno(bytes, "OggS".getBytes(StandardCharsets.US_ASCII));
    }

    private static String sha256(byte[] datos) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(datos));
    }

    @org.junit.jupiter.api.BeforeEach
    void conMinioReal() {
        minio = MinioDePrueba.adaptador();
        cuAdjuntos = construir(minio, Duration.ofMinutes(5));
    }

    private CU152Adjuntos construir(AlmacenS3Adaptador almacenReal, Duration vigenciaDeUrl) {
        return new CU152Adjuntos(
                tx,
                acceso,
                adjuntos,
                mensajes,
                new RastroDeLecturas(),
                limite,
                AlmacenDeEnsayo.proveedor(almacenReal),
                10 * MB,
                5 * MB,
                Duration.ofMinutes(5),
                vigenciaDeUrl);
    }

    private int objetosEnMinio(UUID conversacion) {
        return minio.listar(AmbitoArchivo.CHAT, conversacion.toString()).size();
    }

    private ClaveObjeto claveGuardada(UUID adjunto) {
        return ClaveObjeto.de(dslFixtura
                .fetchOne("SELECT clave_objeto FROM conversaciones.adjunto_chat WHERE id = ?", adjunto)
                .get(0, String.class));
    }

    /** Sube y comprueba contra el objeto REAL: tamano exacto, tipo, y SHA-256 de lo guardado igual al del origen. */
    private void subeYQuedaIntacto(UUID conversacion, UUID autor, byte[] origen, Integer duracionMs, String tipo)
            throws Exception {
        var vista = cuAdjuntos.subir(conversacion, new ArchivoSubido(origen.length, origen), duracionMs, como(autor));

        assertThat(vista.tipoDetectado()).isEqualTo(tipo);
        ClaveObjeto clave = claveGuardada(vista.adjuntoId());
        var leido = minio.leer(clave);
        try (var flujo = leido.datos()) {
            assertThat(leido.bytes()).as("tamano del objeto en MinIO").isEqualTo(origen.length);
            assertThat(leido.tipoMime()).isEqualTo(tipo);
            assertThat(sha256(flujo.readAllBytes()))
                    .as("SHA-256 del objeto leido de MinIO")
                    .isEqualTo(sha256(origen));
        }
        assertThat(dslFixtura
                        .fetchOne(
                                "SELECT hash_archivo FROM conversaciones.adjunto_chat WHERE id = ?", vista.adjuntoId())
                        .get(0, String.class))
                .as("SHA-256 registrado en la fila")
                .isEqualTo(sha256(origen));
    }

    @Test
    @DisplayName(
            "rechaza una imagen de 10 MB + 1 con 422 AP-CU152-03 y sin objeto; 10 MB - 1 y 10 MB exactos quedan en MinIO con su tamano y SHA-256")
    void imagenEnLosTresTamanos() throws Exception {
        UUID cliente = usuario();
        UUID conversacion = conversacion(cliente, usuario());

        subeYQuedaIntacto(conversacion, cliente, jpeg(10 * MB - 1), null, "image/jpeg");
        subeYQuedaIntacto(conversacion, cliente, jpeg(10 * MB), null, "image/jpeg");
        assertThat(objetosEnMinio(conversacion)).isEqualTo(2);

        byte[] demasiado = jpeg(10 * MB + 1);
        assertThatThrownBy(() -> cuAdjuntos.subir(
                        conversacion, new ArchivoSubido(demasiado.length, demasiado), null, como(cliente)))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU152-03"));
        assertThat(objetosEnMinio(conversacion))
                .as("el rechazado no llego a MinIO")
                .isEqualTo(2);
    }

    @Test
    @DisplayName(
            "rechaza un audio de 5 MB + 1 con 422 AP-CU152-03 y sin objeto; 5 MB - 1 y 5 MB exactos quedan en MinIO con su tamano y SHA-256")
    void audioEnLosTresTamanos() throws Exception {
        UUID cliente = usuario();
        UUID conversacion = conversacion(cliente, usuario());

        subeYQuedaIntacto(conversacion, cliente, ogg(5 * MB - 1), 60_000, "audio/ogg");
        subeYQuedaIntacto(conversacion, cliente, ogg(5 * MB), 300_000, "audio/ogg");

        byte[] demasiado = ogg(5 * MB + 1);
        assertThatThrownBy(() -> cuAdjuntos.subir(
                        conversacion, new ArchivoSubido(demasiado.length, demasiado), 60_000, como(cliente)))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU152-03"));
        assertThat(objetosEnMinio(conversacion)).isEqualTo(2);
    }

    @Test
    @DisplayName(
            "rechaza a quien ya no trabaja en el negocio; al que sigue y al cliente les llegan la foto y el audio enteros")
    void fotoYAudioDePuntaAPunta() throws Exception {
        UUID cliente = usuario();
        UUID atencion = usuario();
        UUID conversacion = conversacion(cliente, atencion);
        byte[] foto = jpeg(200_000);
        byte[] audio = ogg(80_000);
        UUID laFoto = enviado(conversacion, cliente, "IMAGEN", foto, null);
        UUID elAudio = enviado(conversacion, cliente, "AUDIO", audio, 4_000);

        for (UUID quien : java.util.List.of(cliente, atencion)) {
            var f = cuAdjuntos.contenido(conversacion, laFoto, "203.0.113.7", como(quien));
            assertThat(f.tipo()).isEqualTo("image/jpeg");
            assertThat(f.datos()).hasBinaryContent(foto);
            var a = cuAdjuntos.contenido(conversacion, elAudio, "203.0.113.7", como(quien));
            assertThat(a.tipo()).isEqualTo("audio/ogg");
            assertThat(a.bytes()).isEqualTo(audio.length);
            assertThat(a.datos()).hasBinaryContent(audio);
        }

        dslFixtura.execute(
                "UPDATE conversaciones.miembro_socio_chat SET activo = false WHERE usuario_id = ?", atencion);
        for (UUID ajeno : java.util.List.of(atencion, usuario())) {
            for (UUID adjunto : java.util.List.of(laFoto, elAudio)) {
                assertThatThrownBy(() -> cuAdjuntos.contenido(conversacion, adjunto, "203.0.113.8", como(ajeno)))
                        .isInstanceOf(bo.aportaya.conversaciones.dominio.chat.ErroresDelChat.NoEncontrado.class);
            }
        }
    }

    private UUID enviado(UUID conversacion, UUID autor, String tipo, byte[] bytes, Integer duracionMs) {
        UUID id = cuAdjuntos
                .subir(conversacion, new ArchivoSubido(bytes.length, bytes), duracionMs, como(autor))
                .adjuntoId();
        cu152.enviarComo(
                conversacion, new MensajeAEnviar(UUID.randomUUID(), tipo, null, id, null, null, null), como(autor));
        return id;
    }

    @Test
    @DisplayName("rechaza un ejecutable renombrado como foto con 422 AP-CU152-03 y MinIO no recibe nada")
    void ejecutableRenombrado() {
        UUID cliente = usuario();
        UUID conversacion = conversacion(cliente, usuario());
        byte[] exe = new byte[4096];
        exe[0] = 'M';
        exe[1] = 'Z';

        assertThatThrownBy(
                        () -> cuAdjuntos.subir(conversacion, new ArchivoSubido(exe.length, exe), null, como(cliente)))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU152-03"));
        assertThat(objetosEnMinio(conversacion)).isZero();
        assertThat(contar("SELECT count(*) FROM conversaciones.adjunto_chat WHERE conversacion_id = ?", conversacion))
                .isZero();
    }

    @Test
    @DisplayName("rechaza con 503 AP-CU152-07 si MinIO es inalcanzable, sin fila de adjunto")
    void almacenInalcanzable() {
        UUID cliente = usuario();
        UUID conversacion = conversacion(cliente, usuario());
        // Puerto 1: nadie escucha. El adaptador real falla por conexion, no por un doble que "se cae".
        var sinServidor = new AlmacenS3Adaptador(
                "http://127.0.0.1:1", MinioDePrueba.USUARIO, MinioDePrueba.CLAVE, MinioDePrueba.BUCKET);
        cuAdjuntos = construir(sinServidor, Duration.ofMinutes(5));
        byte[] foto = jpeg(4096);

        assertThatThrownBy(
                        () -> cuAdjuntos.subir(conversacion, new ArchivoSubido(foto.length, foto), null, como(cliente)))
                .isInstanceOf(ErroresDelChat.NoDisponible.class)
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU152-07"));
        assertThat(contar("SELECT count(*) FROM conversaciones.adjunto_chat WHERE conversacion_id = ?", conversacion))
                .isZero();
    }

    private static HttpResponse<byte[]> pedir(String url) throws IOException, InterruptedException {
        return HTTP.send(
                HttpRequest.newBuilder(URI.create(url)).GET().build(), HttpResponse.BodyHandlers.ofByteArray());
    }

    @Test
    @DisplayName("rechaza la URL temporal con la firma alterada o vencida; la vigente sirve el archivo")
    void urlTemporalSirveYVence() throws Exception {
        UUID cliente = usuario();
        UUID atencion = usuario();
        UUID conversacion = conversacion(cliente, atencion);
        byte[] foto = jpeg(64 * 1024);
        cuAdjuntos = construir(minio, Duration.ofSeconds(3));
        UUID adjunto = cuAdjuntos
                .subir(conversacion, new ArchivoSubido(foto.length, foto), null, como(cliente))
                .adjuntoId();
        cu152.enviarComo(
                conversacion,
                new MensajeAEnviar(UUID.randomUUID(), "IMAGEN", null, adjunto, null, null, null),
                como(cliente));

        String url = cuAdjuntos
                .ver(conversacion, adjunto, "203.0.113.7", como(atencion))
                .url();

        assertThat(url).contains("X-Amz-Expires=3").contains("/" + MinioDePrueba.BUCKET + "/chat/");
        var servida = pedir(url);
        assertThat(servida.statusCode()).isEqualTo(200);
        assertThat(sha256(servida.body())).isEqualTo(sha256(foto));
        String alterada = url.replaceFirst("X-Amz-Signature=[0-9a-f]{4}", "X-Amz-Signature=0000");
        assertThat(pedir(alterada).statusCode()).as("firma alterada").isEqualTo(403);

        // Espera acotada por condicion: la URL vence a los 3 s; se consulta cada 500 ms, como mucho 10 s.
        int estado = 200;
        for (int intento = 0; intento < 20 && estado == 200; intento++) {
            java.util.concurrent.locks.LockSupport.parkNanos(
                    Duration.ofMillis(500).toNanos());
            estado = pedir(url).statusCode();
        }
        assertThat(estado).as("tras vencer los 3 s la misma URL ya no sirve").isEqualTo(403);
    }

    @Test
    @DisplayName("compensa con la baja logica contra MinIO real: no falla y no borra bytes")
    void bajaLogicaNoFallaYConservaLosBytes() throws Exception {
        UUID cliente = usuario();
        UUID conversacion = conversacion(cliente, usuario());
        byte[] foto = jpeg(2048);
        UUID adjunto = cuAdjuntos
                .subir(conversacion, new ArchivoSubido(foto.length, foto), null, como(cliente))
                .adjuntoId();
        ClaveObjeto clave = claveGuardada(adjunto);

        minio.marcarDeBaja(clave, "prueba de baja");

        var leido = minio.leer(clave);
        try (var flujo = leido.datos()) {
            assertThat(sha256(flujo.readAllBytes()))
                    .as("los bytes siguen intactos")
                    .isEqualTo(sha256(foto));
        }
        assertThat(objetosEnMinio(conversacion)).as("el objeto sigue ahi").isEqualTo(1);
    }
}
