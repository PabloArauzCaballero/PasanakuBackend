package bo.aportaya.plataforma.web.errores;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import org.apache.catalina.connector.ClientAbortException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;

class ClienteQueCortaTest {

    private final ManejadorGlobalDeErrores manejador = new ManejadorGlobalDeErrores(null);

    @Test
    @DisplayName("un cliente que corta no se contesta ni cuenta como falla; lo demas sigue saliendo 500")
    void corte() {
        var corte = new ClientAbortException(new IOException("Broken pipe"));
        assertThat(manejador.falloNoPrevisto(corte)).isNull();
        assertThat(manejador.falloNoPrevisto(new IllegalStateException("envuelta", corte)))
                .isNull();
        assertThat(manejador.falloNoPrevisto(new AsyncRequestNotUsableException("cortada")))
                .isNull();
        assertThat(manejador.falloNoPrevisto(new IOException("disco"))).isNotNull();
    }
}
