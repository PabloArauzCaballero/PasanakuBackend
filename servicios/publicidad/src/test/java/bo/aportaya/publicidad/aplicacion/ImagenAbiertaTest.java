package bo.aportaya.publicidad.aplicacion;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.publicidad.socios.dominio.AlmacenDelSocio;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ImagenAbiertaTest {

    @Test
    @DisplayName("si la cabecera no se puede leer, el flujo del almacen queda cerrado")
    void cabeceraCortada() {
        var cerrado = new AtomicBoolean();
        var cortado = new InputStream() {
            @Override
            public int read() throws IOException {
                throw new IOException("corte de ensayo");
            }

            @Override
            public void close() {
                cerrado.set(true);
            }
        };

        assertThatThrownBy(() -> ImagenAbierta.de(new AlmacenDelSocio.Abierto(cortado, 10)))
                .isInstanceOf(AlmacenDelSocio.AlmacenNoDisponible.class);
        org.assertj.core.api.Assertions.assertThat(cerrado).isTrue();
    }
}
