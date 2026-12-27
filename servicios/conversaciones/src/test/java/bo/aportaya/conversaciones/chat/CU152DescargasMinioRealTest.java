package bo.aportaya.conversaciones.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.archivos.AlmacenS3Adaptador;
import bo.aportaya.plataforma.archivos.AmbitoArchivo;
import bo.aportaya.plataforma.archivos.ClaveObjeto;
import bo.aportaya.plataforma.archivos.ContenidoEntrante;
import bo.aportaya.plataforma.archivos.DestinoDeObjeto;
import bo.aportaya.plataforma.dominio.CupoDeMemoria;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.zip.CRC32;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** Condicion 127 · entregar un adjunto no lo carga en memoria, salvo que haya que limpiarlo, y entonces pide lugar. */
class CU152DescargasMinioRealTest {

    private final AlmacenS3Adaptador minio = MinioDePrueba.adaptador();

    @Test
    @Timeout(60)
    @DisplayName("concurrencia: con el cupo lleno, lo ya guardado limpio se entrega y lo de antes espera y recibe 503")
    void entregar() throws IOException {
        var nuevo = guardar(FotoDeEnsayo.jpegDeCostado()).clave();
        var ruta = AmbitoArchivo.CHAT.prefijo() + "/de-antes/foto.jpg";
        MinioDePrueba.ponerCrudo(ruta, FotoDeEnsayo.jpegDeCostado());
        var viejo = ClaveObjeto.de("s3://" + ruta);

        var lleno = CupoDeMemoria.DE_SUBIDAS.tomar(-1);
        try {
            try (var datos = minio.leer(nuevo).datos()) {
                assertThat(FotoDeEnsayo.diceDonde(datos.readAllBytes())).isFalse();
            }
            assertThatThrownBy(() -> minio.leer(viejo)).isInstanceOf(ServicioNoDisponible.class);
        } finally {
            lleno.close();
        }

        var entregando = minio.leer(viejo);
        assertThatThrownBy(() -> CupoDeMemoria.DE_SUBIDAS.tomar(-1)).isInstanceOf(ServicioNoDisponible.class);
        try (var datos = entregando.datos()) {
            assertThat(FotoDeEnsayo.diceDonde(datos.readAllBytes())).isFalse();
        }
        CupoDeMemoria.DE_SUBIDAS.tomar(-1).close();
    }

    @Test
    @DisplayName("rechaza una foto de mas de 8000 de lado, y la de 8000 entra")
    void medidas() {
        assertThatThrownBy(() -> guardar(png(8001, 10))).isInstanceOf(ErrorDeDominio.class);
        assertThat(guardar(png(8000, 10)).tipoMime()).isEqualTo("image/png");
    }

    private bo.aportaya.plataforma.archivos.ArchivoGuardado guardar(byte[] foto) {
        return minio.guardar(
                new ContenidoEntrante(new ByteArrayInputStream(foto), foto.length, null),
                AmbitoArchivo.CHAT,
                new DestinoDeObjeto("conversacion", "adjunto"));
    }

    private static byte[] png(int ancho, int alto) {
        var cabecera = ByteBuffer.allocate(13)
                .putInt(ancho)
                .putInt(alto)
                .put((byte) 8)
                .put((byte) 2)
                .array();
        var salida = ByteBuffer.allocate(8 + 25 + 16 + 12).putLong(0x89504E470D0A1A0AL);
        trozo(salida, "IHDR", cabecera);
        trozo(salida, "IDAT", new byte[4]);
        trozo(salida, "IEND", new byte[0]);
        return salida.array();
    }

    private static void trozo(ByteBuffer en, String tipo, byte[] datos) {
        var suma = new CRC32();
        suma.update(tipo.getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        suma.update(datos);
        en.putInt(datos.length)
                .put(tipo.getBytes(java.nio.charset.StandardCharsets.US_ASCII))
                .put(datos);
        en.putInt((int) suma.getValue());
    }
}
