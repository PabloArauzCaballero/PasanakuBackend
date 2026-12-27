package bo.aportaya.conversaciones.chat;

import static bo.aportaya.conversaciones.chat.CU160PedirAyudaTest.rechaza;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.conversaciones.aplicacion.chat.CU152Adjuntos;
import bo.aportaya.conversaciones.aplicacion.chat.CU152Adjuntos.ArchivoSubido;
import bo.aportaya.conversaciones.aplicacion.soporte.AdjuntosDelTicket;
import bo.aportaya.conversaciones.aplicacion.soporte.CU160Conversar.Lado;
import bo.aportaya.conversaciones.infraestructura.chat.RastroDeLecturas;
import bo.aportaya.plataforma.archivos.AlmacenS3Adaptador;
import bo.aportaya.plataforma.archivos.AmbitoArchivo;
import bo.aportaya.plataforma.archivos.ArchivoGuardado;
import bo.aportaya.plataforma.archivos.ClaveObjeto;
import bo.aportaya.plataforma.archivos.ContenidoEntrante;
import bo.aportaya.plataforma.archivos.DestinoDeObjeto;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Condicion 111 · la foto queda GUARDADA sin la ubicacion ni los datos del telefono. Se mira el objeto crudo del MinIO real,
 * no lo que entrega el servicio, que ya limpiaba al salir (285).
 */
class CU152FotosSinRastroAlSubirMinioRealTest extends BaseDeSoporte {

    private static final int MB = 1024 * 1024;

    private AlmacenS3Adaptador minio;

    @BeforeEach
    void conMinioReal() {
        minio = MinioDePrueba.adaptador();
        cuAdjuntos = new CU152Adjuntos(
                tx,
                acceso,
                adjuntos,
                mensajes,
                new RastroDeLecturas(),
                limite,
                AlmacenDeEnsayo.proveedor(minio),
                10 * MB,
                5 * MB,
                Duration.ofMinutes(5),
                Duration.ofMinutes(5));
        fotos = new AdjuntosDelTicket(
                tx,
                conversar,
                new bo.aportaya.conversaciones.infraestructura.soporte.HiloDelTicketRepositorio(),
                new bo.aportaya.conversaciones.aplicacion.soporte.LimitesDeSoporte(
                        new bo.aportaya.conversaciones.infraestructura.soporte.HiloDelTicketRepositorio(),
                        parametros()),
                new RastroDeLecturas(),
                AlmacenDeEnsayo.proveedor(minio),
                10L * MB);
    }

    static List<Arguments> conUbicacion() {
        return List.of(
                Arguments.of("image/jpeg", FotoDeEnsayo.jpegDeCostado()),
                Arguments.of("image/png", FotoDeEnsayo.pngConUbicacion()),
                Arguments.of("image/webp", FotoDeEnsayo.webpConUbicacion()));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("conUbicacion")
    @DisplayName("cuadre · chat y soporte: el objeto no dice donde se hizo, y la fila lleva su peso y su huella")
    void enElChatYEnSoporte(String tipo, byte[] original) {
        assertThat(FotoDeEnsayo.diceDonde(original)).isTrue();
        UUID persona = usuario();
        UUID conversacion = conversacion(persona, usuario());
        var archivo = new ArchivoSubido(original.length, original);

        var enChat = cuAdjuntos.subir(conversacion, archivo, null, como(persona));
        comparar("adjunto_chat", enChat.adjuntoId(), enChat.bytes(), tipo);

        var enSoporte = fotos.subir(ticketDe(persona), Lado.PERSONA, archivo, como(persona));
        comparar("adjunto_ticket", enSoporte.id(), enSoporte.bytes(), tipo);
    }

    private void comparar(String tabla, UUID id, long respondido, String tipo) {
        var fila = dslFixtura
                .selectFrom(DSL.table(DSL.name("conversaciones", tabla)))
                .where(DSL.field(DSL.name("id"), UUID.class).eq(id))
                .fetchOne();
        byte[] guardado = MinioDePrueba.crudo(
                ClaveObjeto.de(fila.get("clave_objeto", String.class)).nombreEnBucket());
        assertThat(FotoDeEnsayo.diceDonde(guardado)).as(tabla).isFalse();
        assertThat(fila.get("bytes", Long.class)).as(tabla).isEqualTo(guardado.length);
        assertThat(respondido).as(tabla).isEqualTo(guardado.length);
        assertThat(fila.get("hash_archivo", String.class)).as(tabla).isEqualTo(sha256(guardado));
        assertThat(fila.get("tipo_detectado", String.class)).isEqualTo(tipo);
    }

    @Test
    @DisplayName(
            "cuadre · foto de perfil de costado: se guarda sin la ubicacion, con los mismos pixeles y su orientacion")
    void seSigueViendoDerecha() throws Exception {
        byte[] guardado = crudo(guardar(FotoDeEnsayo.jpegDeCostado(), AmbitoArchivo.PERFIL));

        assertThat(FotoDeEnsayo.diceDonde(guardado)).isFalse();
        // Un EXIF con una sola entrada (0x0112): la foto se sacó de costado y se tiene que ver derecha.
        assertThat(new String(guardado, 6, 6, StandardCharsets.ISO_8859_1)).isEqualTo("Exif\0\0");
        assertThat(HexFormat.of().formatHex(guardado, 20, 32)).isEqualTo("000101120003000000010006");
        var esperada = ImageIO.read(new ByteArrayInputStream(FotoDeEnsayo.jpegQueSeAbre()));
        var vista = ImageIO.read(new ByteArrayInputStream(guardado));
        assertThat(vista.getRGB(0, 0, 16, 8, null, 0, 16)).isEqualTo(esperada.getRGB(0, 0, 16, 8, null, 0, 16));
        // Ya limpia, tambien puede darse su enlace directo.
        assertThat(minio.listar(AmbitoArchivo.PERFIL, "persona")).isNotEmpty();
    }

    @Test
    @DisplayName("cuadre · una foto sin metadatos se guarda igual, byte por byte; la cedula, con todo: es evidencia")
    void loQueNoCambia() {
        byte[] limpia = FotoDeEnsayo.jpegQueSeAbre();
        assertThat(crudo(guardar(limpia, AmbitoArchivo.PERFIL))).isEqualTo(limpia);

        byte[] cedula = FotoDeEnsayo.jpegDeCostado();
        var guardada = guardar(cedula, AmbitoArchivo.IDENTIDAD);
        assertThat(crudo(guardada)).isEqualTo(cedula);
        assertThat(guardada.hashSha256()).isEqualTo(sha256(cedula));
    }

    @Test
    @DisplayName("cuadre · la foto de perfil no guarda el nombre que tenia el archivo en el telefono; la cedula, si")
    void sinElNombreOriginal() {
        byte[] foto = FotoDeEnsayo.jpegQueSeAbre();
        var perfil = guardar(foto, AmbitoArchivo.PERFIL).clave().nombreEnBucket();
        assertThat(MinioDePrueba.metadatos(perfil))
                .contains("image/jpeg")
                .doesNotContainIgnoringCase("nombre-original");
        var cedula = guardar(foto, AmbitoArchivo.IDENTIDAD).clave().nombreEnBucket();
        assertThat(MinioDePrueba.metadatos(cedula)).containsIgnoringCase("nombre-original");
    }

    @Test
    @DisplayName("rechaza un archivo que dice ser foto y no lo es, y una foto cortada: no guarda nada")
    void noEsUnaFoto() {
        byte[] foto = FotoDeEnsayo.jpegDeCostado();
        byte[] disfrazado = "\u00ff\u00d8\u00ffesto no es una foto".getBytes(StandardCharsets.ISO_8859_1);
        for (byte[] malo : List.of(
                "<html>foto.jpg</html>".getBytes(StandardCharsets.UTF_8),
                disfrazado,
                Arrays.copyOf(foto, foto.length - 5))) {
            var destino = new DestinoDeObjeto("rechazada", "foto");
            assertThatThrownBy(() -> minio.guardar(entrante(malo), AmbitoArchivo.PERFIL, destino))
                    .isInstanceOf(ErrorDeDominio.class);
            assertThat(minio.listar(AmbitoArchivo.PERFIL, "rechazada")).isEmpty();
        }
        UUID persona = usuario();
        UUID ticket = ticketDe(persona);
        rechaza(
                () -> fotos.subir(
                        ticket, Lado.PERSONA, new ArchivoSubido(disfrazado.length, disfrazado), como(persona)),
                "AP-CU160-05");
    }

    @Test
    @DisplayName("rechaza una foto de medidas enormes diciendo por que, en el chat y en soporte")
    void elMotivoDelRechazo() {
        byte[] enorme = FotoDeEnsayo.jpegDe(2_000);
        for (int i : new int[] {7, 9}) { // alto y ancho: 9000 x 9000
            enorme[i] = 0x23;
            enorme[i + 1] = 0x28;
        }
        UUID persona = usuario();
        UUID conversacion = conversacion(persona, usuario());
        UUID ticket = ticketDe(persona);
        var archivo = new ArchivoSubido(enorme.length, enorme);

        assertThatThrownBy(() -> cuAdjuntos.subir(conversacion, archivo, null, como(persona)))
                .hasMessageContaining("demasiado grande");
        assertThatThrownBy(() -> fotos.subir(ticket, Lado.PERSONA, archivo, como(persona)))
                .hasMessageContaining("demasiado grande");
    }

    private ArchivoGuardado guardar(byte[] datos, AmbitoArchivo ambito) {
        return minio.guardar(entrante(datos), ambito, new DestinoDeObjeto("persona", "foto"));
    }

    private static ContenidoEntrante entrante(byte[] datos) {
        return new ContenidoEntrante(new ByteArrayInputStream(datos), datos.length, "foto.jpg");
    }

    private static byte[] crudo(ArchivoGuardado guardado) {
        return MinioDePrueba.crudo(guardado.clave().nombreEnBucket());
    }

    private static String sha256(byte[] datos) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(datos));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
