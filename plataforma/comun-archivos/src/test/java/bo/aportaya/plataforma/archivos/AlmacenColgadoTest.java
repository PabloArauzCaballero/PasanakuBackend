package bo.aportaya.plataforma.archivos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import bo.aportaya.plataforma.dominio.PlazosDeSubida;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Condicion 127: un almacen colgado no retiene la subida, ni su lugar en memoria, mas que el plazo declarado, y al volver no
 * queda ningun pedido suyo vivo ni por salir.
 */
class AlmacenColgadoTest {

    private static final byte[] PDF = "%PDF-1.4\n%%EOF\n".getBytes(StandardCharsets.US_ASCII);

    @Test
    @Timeout(20)
    @DisplayName("invalido: el almacen acepta la conexion y nunca contesta: guardar falla dentro de su plazo")
    void nuncaContesta() throws Exception {
        try (var mudo = new AlmacenDeMentira(Duration.ofHours(1))) {
            guardarFalla(almacen(mudo), PDF, AmbitoArchivo.COMPROBANTE);

            nadaQuedaVivoNiSale(mudo);
        }
    }

    @Test
    @Timeout(20)
    @DisplayName("limite: contesta tarde la ubicacion y nunca la subida: el plazo es uno solo para todo el guardado")
    void elPlazoEsDeTodoElGuardado() throws Exception {
        try (var lento = new AlmacenDeMentira(PlazosDeSubida.GUARDADO.minusSeconds(2))) {
            guardarFalla(almacen(lento), PDF, AmbitoArchivo.COMPROBANTE);

            nadaQuedaVivoNiSale(lento);
        }
    }

    @Test
    @Timeout(20)
    @DisplayName("limite: vence entre la ubicacion y la subida: no llega ningun PUT despues")
    void venceAntesDeSubir() throws Exception {
        try (var lento = new AlmacenDeMentira(Duration.ofMillis(1500))) {
            var subida =
                    new SubidaConPlazo(lento.url(), "prueba", "sintetica", new okhttp3.OkHttpClient.Builder().build());
            var pedido = io.minio.PutObjectArgs.builder().bucket("prueba").object("comprobante/a.pdf").stream(
                            new ByteArrayInputStream(PDF), PDF.length, -1)
                    .build();

            assertThatThrownBy(() -> subida.subir(
                            pedido, System.nanoTime() + Duration.ofSeconds(1).toNanos()))
                    .isInstanceOf(java.util.concurrent.TimeoutException.class);

            nadaQuedaVivoNiSale(lento);
            assertThat(lento.subidas()).isZero();
        }
    }

    @Test
    @Timeout(30)
    @DisplayName("limite: una subida por partes que no contesta corta en el plazo y no sigue mandando partes")
    void porPartes() throws Exception {
        var grande = new byte[6 * 1024 * 1024];
        System.arraycopy(PDF, 0, grande, 0, PDF.length);
        try (var mudo = new AlmacenDeMentira(Duration.ZERO)) {
            guardarFalla(almacen(mudo), grande, AmbitoArchivo.IDENTIDAD);

            nadaQuedaVivoNiSale(mudo);
            assertThat(mudo.subidas()).isEqualTo(1);
        }
    }

    @Test
    @Timeout(30)
    @DisplayName("invalido: muchas subidas contra un almacen mudo: no quedan pedidos en cola ni vivos")
    void muchasALaVez() throws Exception {
        try (var mudo = new AlmacenDeMentira(Duration.ZERO);
                var hilos = Executors.newVirtualThreadPerTaskExecutor()) {
            var almacen = almacen(mudo);
            var subidas = IntStream.range(0, 20)
                    .mapToObj(i -> hilos.submit(() -> guardarFalla(almacen, PDF, AmbitoArchivo.COMPROBANTE)))
                    .toList();
            for (var subida : subidas) {
                subida.get();
            }

            nadaQuedaVivoNiSale(mudo);
        }
    }

    private static AlmacenS3Adaptador almacen(AlmacenDeMentira servidor) {
        return new AlmacenS3Adaptador(servidor.url(), "prueba", "sintetica", "prueba");
    }

    private static void guardarFalla(AlmacenS3Adaptador almacen, byte[] datos, AmbitoArchivo ambito) {
        long desde = System.nanoTime();
        assertThatThrownBy(() -> almacen.guardar(
                        new ContenidoEntrante(new ByteArrayInputStream(datos), datos.length, "hoja.pdf"),
                        ambito,
                        new DestinoDeObjeto("grupo", "comprobante")))
                .isInstanceOf(ErrorDeDominio.class);
        assertThat(Duration.ofNanos(System.nanoTime() - desde)).isLessThan(PlazosDeSubida.GUARDADO.plusSeconds(1));
    }

    /** Se mira mas alla de un plazo entero: lo que hubiera quedado en cola saldria en ese rato. */
    private static void nadaQuedaVivoNiSale(AlmacenDeMentira servidor) throws InterruptedException {
        Thread.sleep(200);
        int llegados = servidor.pedidos.size();
        assertThat(servidor.abiertas).as("pedidos vivos al volver").hasValue(0);
        Thread.sleep(PlazosDeSubida.GUARDADO.plusSeconds(1).toMillis());
        assertThat(servidor.pedidos).as("pedidos que salen despues").hasSize(llegados);
    }
}
