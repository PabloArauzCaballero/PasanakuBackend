package bo.aportaya.plataforma.archivos;

import bo.aportaya.plataforma.dominio.CupoDeMemoria;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;

/** Devuelve el lugar del cupo, una sola vez, cuando se leyo todo o cuando quien entrega cierra el flujo. */
final class FlujoConLugar extends FilterInputStream {

    private CupoDeMemoria.Lugar lugar;

    FlujoConLugar(InputStream datos, CupoDeMemoria.Lugar lugar) {
        super(datos);
        this.lugar = lugar;
    }

    @Override
    public int read() throws IOException {
        return alFinal(super.read());
    }

    @Override
    public int read(byte[] destino, int desde, int largo) throws IOException {
        return alFinal(super.read(destino, desde, largo));
    }

    @Override
    public void close() throws IOException {
        try {
            super.close();
        } finally {
            soltar();
        }
    }

    private int alFinal(int leido) {
        if (leido < 0) {
            soltar();
        }
        return leido;
    }

    private synchronized void soltar() {
        if (lugar != null) {
            lugar.close();
            lugar = null;
        }
    }
}
