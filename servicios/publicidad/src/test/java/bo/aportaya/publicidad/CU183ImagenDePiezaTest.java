package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.publicidad.aplicacion.ImagenesDeAnuncio.Subida;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-183 · subir la imagen, con el rol real: queda guardada, en cola de revision y una sola vez. */
class CU183ImagenDePiezaTest extends EscenarioDeAnuncios {

    @Test
    @DisplayName(
            "Dada una imagen JPG o PNG · Cuando se la sube · Entonces queda pendiente de revisión y se la puede volver a ver")
    void correcto() {
        byte[] original = png(1200, 600);
        var subida = comoServicio(
                () -> imagenes.subir(new Subida(anuncianteId, "Oferta", null, original), UUID.randomUUID(), operadora));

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
    @DisplayName("reintento: la misma clave dos veces deja una sola imagen y un solo archivo")
    void reintento() {
        UUID clave = UUID.randomUUID();
        var subida = new Subida(anuncianteId, "Oferta", null, png(1200, 600));

        var una = comoServicio(() -> imagenes.subir(subida, clave, operadora));
        var otra = comoServicio(() -> imagenes.subir(subida, clave, operadora));

        assertThat(otra.id()).isEqualTo(una.id());
        assertThat(almacen.objetos).hasSize(1);
    }

    @Test
    @DisplayName(
            "Dado un archivo que no es una imagen aunque se llame «foto.png» · Cuando se lo sube · Entonces responde 422 IMAGEN_NO_ADMITIDA y no queda nada guardado")
    void invalido() {
        var falsa = new Subida(anuncianteId, "foto.png", null, "no soy una foto".getBytes(StandardCharsets.UTF_8));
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
        var buena = new Subida(anuncianteId, "Oferta", null, png(1200, 600));
        assertThatThrownBy(() -> comoServicio(() -> imagenes.subir(buena, UUID.randomUUID(), operadora)))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class, e -> assertThat(e.estadoHttp()).isEqualTo(503));

        assertThat(almacen.objetos).isEmpty();
        assertThat(contar("SELECT count(*)::int FROM publicidad.pieza_creativa WHERE anunciante_id = ?", anuncianteId))
                .isZero();
    }
}
