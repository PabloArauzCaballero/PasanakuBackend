package bo.aportaya.plataforma.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 127 · un archivo grande se lee completo, sin pedir nunca mas de un tramo. */
class LecturaPorTramosTest {

    private static final int BYTES = 3 * LecturaPorTramos.TRAMO + 17;

    /** Anota el pedido mas grande y si lo cerraron. */
    private static final class Fuente extends ByteArrayInputStream {
        private int mayorPedido;
        private boolean cerrada;

        Fuente(byte[] datos) {
            super(datos);
        }

        @Override
        public synchronized int read(byte[] destino, int desde, int cuantos) {
            mayorPedido = Math.max(mayorPedido, cuantos);
            return super.read(destino, desde, cuantos);
        }

        @Override
        public synchronized byte[] readAllBytes() {
            throw new AssertionError("se pidio de un solo golpe");
        }

        @Override
        public int readNBytes(byte[] destino, int desde, int cuantos) {
            throw new AssertionError("se pidio de un solo golpe");
        }

        @Override
        public byte[] readNBytes(int cuantos) {
            throw new AssertionError("se pidio de un solo golpe");
        }

        @Override
        public void close() {
            cerrada = true;
        }
    }

    private static byte[] contenido() {
        byte[] datos = new byte[BYTES];
        // Cada tramo sale distinto del anterior: uno repetido, salteado o corrido se nota.
        for (int i = 0; i < datos.length; i++) {
            datos[i] = (byte) (i * 31 + (i >>> 8) * 17 + (i >>> 16) * 7);
        }
        return datos;
    }

    @Test
    @DisplayName("lee todo, igual, por tramos, y cierra; se sepa o no cuanto pesa")
    void completo() throws IOException {
        var conPeso = new Fuente(contenido());
        assertThat(LecturaPorTramos.todo(conPeso, BYTES)).isEqualTo(contenido());
        var sinPeso = new Fuente(contenido());
        assertThat(LecturaPorTramos.hasta(sinPeso, BYTES + 5)).isEqualTo(contenido());
        for (var fuente : new Fuente[] {conPeso, sinPeso}) {
            assertThat(fuente.mayorPedido).isPositive().isLessThanOrEqualTo(LecturaPorTramos.TRAMO);
            assertThat(fuente.cerrada).isTrue();
        }
    }

    @Test
    @DisplayName("limite: con menos de lo que dice, lo que trae; con mas, no se acepta; y el tope corta justo")
    void pesoEquivocado() throws IOException {
        assertThat(LecturaPorTramos.todo(new Fuente(contenido()), BYTES + 100)).isEqualTo(contenido());
        assertThat(LecturaPorTramos.todo(new Fuente(new byte[0]), 0)).isEmpty();
        assertThatThrownBy(() -> LecturaPorTramos.todo(new Fuente(contenido()), BYTES - 1))
                .isInstanceOf(IOException.class);
        assertThat(LecturaPorTramos.hasta(new Fuente(contenido()), 100)).hasSize(100);
    }
}
