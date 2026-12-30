package bo.aportaya.nucleofinanciero.aplicacion;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** ADR-056 · lo que entra al fondo por una reposicion o un aporte no se confunde con un recargo ni con el pozo. */
class DestinoDelCobroTest {

    private static DestinoDelCobro de(String tipo) {
        return DestinoDelCobro.de(Optional.ofNullable(tipo), Optional.empty());
    }

    @Test
    @DisplayName("correcto, limite e invalido: cada tipo va a lo suyo; uno ausente o desconocido va al grupo")
    void cadaTipoASuDestino() {
        assertThat(de("REPOSICION_COBERTURA")).isEqualTo(DestinoDelCobro.FONDO_REPOSICION);
        assertThat(de("APORTE_FONDO_GARANTIA")).isEqualTo(DestinoDelCobro.FONDO_APORTE);
        assertThat(DestinoDelCobro.FONDO_REPOSICION.esDelFondo()).isTrue();
        assertThat(DestinoDelCobro.FONDO_APORTE.cuentaLogica).isEqualTo("FONDO_DEL_GRUPO");
        assertThat(de(null)).isEqualTo(DestinoDelCobro.GRUPO);
        assertThat(de("OTRO")).isEqualTo(DestinoDelCobro.GRUPO);
    }
}
