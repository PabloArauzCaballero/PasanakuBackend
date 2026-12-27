package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ArchivoPorLeer;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.publicidad.aplicacion.ImagenesDeAnuncio.Subida;
import bo.aportaya.publicidad.dominio.ImagenDeAnuncio;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-183 · subir la imagen, con el rol real: queda guardada, en cola de revision y una sola vez. */
class CU183ImagenDePiezaTest extends EscenarioDeAnuncios {

    @Test
    @DisplayName(
            "Dada una imagen JPG o PNG · Cuando se la sube · Entonces queda pendiente de revisión y se la puede volver a ver")
    void correcto() {
        byte[] original = png(1200, 600);
        var subida = comoServicio(() -> imagenes.subir(
                new Subida(anuncianteId, "Oferta", null, ArchivoPorLeer.de(original)), UUID.randomUUID(), operadora));

        assertThat(subida.estado()).isEqualTo("PENDIENTE");
        assertThat(contar(
                        "SELECT count(*)::int FROM publicidad.pieza_creativa WHERE id = ? AND url_recurso LIKE 'publicidad/anuncios/%'",
                        subida.id()))
                .isEqualTo(1);
        var contenido = comoServicio(() -> imagenes.contenidoDeLaPieza(subida.id(), operadora));
        assertThat(contenido.datos()).isEqualTo(original);
        assertThat(contenido.tipoMime()).isEqualTo("image/png");
    }

    @Test
    @DisplayName("rechaza guardar o entregar la ubicacion y los datos del telefono que traia la foto")
    void sinRastro() {
        String marca = "GPS-16.4955-68.1336";
        byte[] conRastro = jpegConRastro(marca);
        assertThat(texto(conRastro)).contains(marca);

        var subida = comoServicio(() -> imagenes.subir(
                new Subida(anuncianteId, "Oferta", null, ArchivoPorLeer.de(conRastro)), UUID.randomUUID(), operadora));

        assertThat(almacen.objetos.values()).singleElement().satisfies(guardada -> assertThat(texto(guardada))
                .doesNotContain(marca)
                .doesNotContain("Exif"));
        var contenido = comoServicio(() -> imagenes.contenidoDeLaPieza(subida.id(), operadora));
        byte[] servida = contenido.datos(); // se entrega de corrido: se lee una sola vez
        assertThat(texto(servida)).doesNotContain(marca);
        var vista = ImagenDeAnuncio.de(servida);
        assertThat(vista.ancho()).isEqualTo(1200);
        assertThat(vista.alto()).isEqualTo(600);
    }

    private static String texto(byte[] datos) {
        return new String(datos, StandardCharsets.ISO_8859_1);
    }

    /** Un JPEG sintetico con la marca en un bloque Exif y otra vez despues del fin de la imagen. */
    private static byte[] jpegConRastro(String marca) {
        try {
            var limpio = new ByteArrayOutputStream();
            ImageIO.write(new BufferedImage(1200, 600, BufferedImage.TYPE_INT_RGB), "jpg", limpio);
            byte[] exif = ("Exif\0\0" + marca).getBytes(StandardCharsets.ISO_8859_1);
            var salida = new ByteArrayOutputStream();
            salida.write(limpio.toByteArray(), 0, 2);
            salida.writeBytes(new byte[] {(byte) 0xFF, (byte) 0xE1, 0, (byte) (exif.length + 2)});
            salida.writeBytes(exif);
            salida.write(limpio.toByteArray(), 2, limpio.size() - 2);
            salida.writeBytes(marca.getBytes(StandardCharsets.ISO_8859_1));
            return salida.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Test
    @DisplayName("reintento: la misma clave dos veces deja una sola imagen y un solo archivo")
    void reintento() {
        UUID clave = UUID.randomUUID();
        var subida = new Subida(anuncianteId, "Oferta", null, ArchivoPorLeer.de(png(1200, 600)));

        var una = comoServicio(() -> imagenes.subir(subida, clave, operadora));
        var otra = comoServicio(() -> imagenes.subir(subida, clave, operadora));

        assertThat(otra.id()).isEqualTo(una.id());
        assertThat(almacen.objetos).hasSize(1);
    }

    @Test
    @DisplayName("rechaza lo que pasa de 2 MB por un byte, y lo vacio, sin leerlo")
    void pesoSinLeer() {
        for (long bytes : new long[] {2L * 1024 * 1024 + 1, 0}) {
            var archivo = new ArchivoPorLeer(bytes, () -> {
                throw new AssertionError("no se tenia que leer");
            });
            assertThatThrownBy(() -> comoServicio(() -> imagenes.subir(
                            new Subida(anuncianteId, "Oferta", null, archivo), UUID.randomUUID(), operadora)))
                    .isInstanceOf(bo.aportaya.plataforma.dominio.ErrorDeNegocio.class);
        }
        assertThat(almacen.objetos).isEmpty();
    }

    @Test
    @DisplayName("concurrencia: la misma subida varias veces a la vez deja una sola imagen y todas la reciben")
    void aLaVez() throws Exception {
        UUID clave = UUID.randomUUID();
        var subida = new Subida(anuncianteId, "Oferta", null, ArchivoPorLeer.de(png(1200, 600)));
        int veces = 4;
        var largada = new CountDownLatch(1);
        var hilos = Executors.newFixedThreadPool(veces);
        try {
            var pedidos = new ArrayList<Future<UUID>>();
            for (int i = 0; i < veces; i++) {
                pedidos.add(hilos.submit(() -> {
                    largada.await();
                    return imagenes.subir(subida, clave, operadora).id();
                }));
            }
            largada.countDown();
            var ids = new HashSet<UUID>();
            for (var p : pedidos) {
                ids.add(p.get(30, TimeUnit.SECONDS));
            }
            assertThat(ids).hasSize(1);
        } finally {
            hilos.shutdownNow();
        }
        assertThat(contar("SELECT count(*)::int FROM publicidad.pieza_creativa WHERE anunciante_id = ?", anuncianteId))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un archivo que no es una imagen aunque se llame «foto.png» · Cuando se lo sube · Entonces responde 422 IMAGEN_NO_ADMITIDA y no queda nada guardado")
    void invalido() {
        var falsa = new Subida(
                anuncianteId, "foto.png", null, ArchivoPorLeer.de("no soy una foto".getBytes(StandardCharsets.UTF_8)));
        assertThatThrownBy(() -> comoServicio(() -> imagenes.subir(falsa, UUID.randomUUID(), operadora)))
                .hasMessageContaining("no es una imagen JPG o PNG");
        assertThat(almacen.objetos).isEmpty();
        assertThat(contar("SELECT count(*)::int FROM publicidad.pieza_creativa WHERE anunciante_id = ?", anuncianteId))
                .isZero();
    }

    @Test
    @DisplayName("rechaza · con el almacen caido responde 503 y no queda una pieza sin imagen")
    void almacenCaido() {
        almacen.caido = true;
        var buena = new Subida(anuncianteId, "Oferta", null, ArchivoPorLeer.de(png(1200, 600)));
        assertThatThrownBy(() -> comoServicio(() -> imagenes.subir(buena, UUID.randomUUID(), operadora)))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class, e -> assertThat(e.estadoHttp()).isEqualTo(503));

        assertThat(almacen.objetos).isEmpty();
        assertThat(contar("SELECT count(*)::int FROM publicidad.pieza_creativa WHERE anunciante_id = ?", anuncianteId))
                .isZero();
    }
}
