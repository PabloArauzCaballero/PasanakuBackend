package bo.aportaya.plataforma.web.idempotencia;

import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

/** El cuerpo ya se leyo para calcular la huella: se lo vuelve a ofrecer al controlador. */
final class PeticionRepetible extends HttpServletRequestWrapper {

    private final byte[] cuerpo;

    PeticionRepetible(HttpServletRequest peticion, byte[] cuerpo) {
        super(peticion);
        this.cuerpo = cuerpo;
    }

    @Override
    public ServletInputStream getInputStream() {
        ByteArrayInputStream origen = new ByteArrayInputStream(cuerpo);
        return new ServletInputStream() {
            @Override
            public boolean isFinished() {
                return origen.available() == 0;
            }

            @Override
            public boolean isReady() {
                return true;
            }

            @Override
            public void setReadListener(ReadListener oyente) {
                throw new UnsupportedOperationException("lectura asincrona no soportada");
            }

            @Override
            public int read() {
                return origen.read();
            }
        };
    }

    @Override
    public BufferedReader getReader() {
        String codificacion = getCharacterEncoding();
        Charset juego = codificacion == null ? StandardCharsets.UTF_8 : Charset.forName(codificacion);
        return new BufferedReader(new InputStreamReader(getInputStream(), juego));
    }
}
