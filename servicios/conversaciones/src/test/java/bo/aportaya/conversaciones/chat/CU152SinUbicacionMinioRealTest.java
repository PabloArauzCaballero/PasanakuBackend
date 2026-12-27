package bo.aportaya.conversaciones.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.conversaciones.aplicacion.EnvioDeMensajes.MensajeAEnviar;
import bo.aportaya.conversaciones.aplicacion.chat.CU152Adjuntos;
import bo.aportaya.conversaciones.aplicacion.chat.CU152Adjuntos.ArchivoSubido;
import bo.aportaya.conversaciones.infraestructura.chat.RastroDeLecturas;
import bo.aportaya.plataforma.archivos.AlmacenS3Adaptador;
import bo.aportaya.plataforma.archivos.AmbitoArchivo;
import bo.aportaya.plataforma.archivos.ClaveObjeto;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Condicion 285 · ninguna foto ni audio que ve otra persona dice donde se hizo. Contra MinIO y PostgreSQL reales: se mira lo
 * que quedo en el almacen y lo que recibe la otra parte. Limpiar al SUBIR es la 111; esto vale para lo de antes y lo nuevo.
 */
class CU152SinUbicacionMinioRealTest extends BaseDelChat {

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
    }

    static Stream<Arguments> conUbicacion() {
        return Stream.of(
                Arguments.of("image/jpeg", "IMAGEN", FotoDeEnsayo.jpegConUbicacion()),
                Arguments.of("image/png", "IMAGEN", FotoDeEnsayo.pngConUbicacion()),
                Arguments.of("image/webp", "IMAGEN", FotoDeEnsayo.webpConUbicacion()),
                Arguments.of("audio/mp4", "AUDIO", FotoDeEnsayo.m4aConUbicacion()),
                Arguments.of("audio/mp4", "AUDIO", FotoDeEnsayo.audioDeTelefono("mp42", "soun")));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("conUbicacion")
    @DisplayName("cuadre · a las dos partes les llega sin la ubicacion, con el tipo y el largo de lo que reciben")
    void porElChat(String tipo, String mensaje, byte[] original) throws Exception {
        assertThat(FotoDeEnsayo.diceDonde(original)).isTrue();
        UUID cliente = usuario();
        UUID atencion = usuario();
        UUID conversacion = conversacion(cliente, atencion);
        UUID adjunto = cuAdjuntos
                .subir(
                        conversacion,
                        new ArchivoSubido(original.length, original),
                        "AUDIO".equals(mensaje) ? 4_000 : null,
                        como(cliente))
                .adjuntoId();
        cu152.enviarComo(
                conversacion,
                new MensajeAEnviar(UUID.randomUUID(), mensaje, null, adjunto, null, null, null),
                como(cliente));

        for (UUID quien : List.of(cliente, atencion)) {
            var c = cuAdjuntos.contenido(conversacion, adjunto, "203.0.113.7", como(quien));
            byte[] recibido = c.datos().readAllBytes();
            assertThat(FotoDeEnsayo.diceDonde(recibido)).isFalse();
            assertThat(c.tipo()).isEqualTo(tipo);
            assertThat(c.bytes()).isEqualTo(recibido.length);
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("conUbicacion")
    @DisplayName(
            "cuadre · chat, soporte y perfil: lo ya guardado sale limpio, el original queda intacto y no se da su enlace")
    void loDeAntes(String tipo, String mensaje, byte[] original) throws Exception {
        for (AmbitoArchivo ambito : List.of(AmbitoArchivo.CHAT, AmbitoArchivo.PERFIL)) {
            var clave = new ClaveObjeto("s3", ambito.prefijo() + "/" + UUID.randomUUID() + "/vieja");
            MinioDePrueba.ponerCrudo(clave.nombreEnBucket(), original);

            var sale = minio.leer(clave);

            byte[] recibido = sale.datos().readAllBytes();
            assertThat(FotoDeEnsayo.diceDonde(recibido)).isFalse();
            assertThat(sale.bytes()).isEqualTo(recibido.length);
            assertThat(sale.tipoMime()).isEqualTo(tipo);
            assertThat(MinioDePrueba.crudo(clave.nombreEnBucket())).isEqualTo(original);
            assertThatThrownBy(() -> minio.urlTemporal(clave, Duration.ofMinutes(1)))
                    .isInstanceOf(ErrorDeDominio.class);
        }
    }

    @Test
    @DisplayName("cuadre · la cedula no se toca, es evidencia; una foto que ya esta limpia si tiene enlace")
    void loQueNoCambia() throws Exception {
        byte[] original = FotoDeEnsayo.jpegConUbicacion();
        var cedula = new ClaveObjeto("s3", AmbitoArchivo.IDENTIDAD.prefijo() + "/" + UUID.randomUUID() + "/anverso");
        MinioDePrueba.ponerCrudo(cedula.nombreEnBucket(), original);
        assertThat(minio.leer(cedula).datos()).hasBinaryContent(original);
        assertThat(minio.urlTemporal(cedula, Duration.ofMinutes(1))).startsWith("http");

        var limpia = new ClaveObjeto("s3", AmbitoArchivo.CHAT.prefijo() + "/" + UUID.randomUUID() + "/limpia");
        MinioDePrueba.ponerCrudo(limpia.nombreEnBucket(), FotoDeEnsayo.jpegDe(500));
        assertThat(minio.leer(limpia).datos()).hasBinaryContent(FotoDeEnsayo.jpegDe(500));
        assertThat(minio.urlTemporal(limpia, Duration.ofMinutes(1))).startsWith("http");
    }

    @Test
    @DisplayName(
            "rechaza con 422 AP-CU152-03 un video con la marca de un audio de Android y un audio cortado; no guarda nada")
    void audiosQueNoSon() {
        UUID cliente = usuario();
        UUID conversacion = conversacion(cliente, usuario());
        byte[] audio = FotoDeEnsayo.audioDeTelefono("mp42", "soun");
        for (byte[] malo :
                List.of(FotoDeEnsayo.audioDeTelefono("mp42", "vide"), Arrays.copyOf(audio, audio.length - 1))) {
            assertThatThrownBy(() ->
                            cuAdjuntos.subir(conversacion, new ArchivoSubido(malo.length, malo), 1_000, como(cliente)))
                    .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU152-03"));
        }
        assertThat(minio.listar(AmbitoArchivo.CHAT, conversacion.toString())).isEmpty();
    }

    @Test
    @DisplayName("rechaza entregar una foto o un audio que no se pueden abrir: no se sabe que llevan")
    void danados() throws Exception {
        for (byte[] entero : List.of(
                FotoDeEnsayo.jpegConUbicacion(), FotoDeEnsayo.pngConUbicacion(), FotoDeEnsayo.m4aConUbicacion())) {
            var clave = new ClaveObjeto("s3", AmbitoArchivo.CHAT.prefijo() + "/" + UUID.randomUUID() + "/cortada");
            MinioDePrueba.ponerCrudo(clave.nombreEnBucket(), Arrays.copyOf(entero, entero.length - 5));
            assertThatThrownBy(() -> minio.leer(clave)).isInstanceOf(ErrorDeDominio.class);
        }
    }
}
