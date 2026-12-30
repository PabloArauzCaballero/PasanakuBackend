package bo.aportaya.nucleofinanciero.aplicacion;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** ADR-056 · lo que entra al fondo por una reposicion o un aporte no se confunde con un recargo ni con el pozo. */
class DestinoDelCobroTest {

    private static DestinoDelCobro de(String tipo, boolean modeloA) {
        return DestinoDelCobro.de(Optional.ofNullable(tipo), Optional.empty(), modeloA);
    }

    @Test
    @DisplayName("encendido: cada tipo va a lo suyo; uno ausente o desconocido va al grupo")
    void cadaTipoASuDestino() {
        assertThat(de("REPOSICION_COBERTURA", true)).isEqualTo(DestinoDelCobro.FONDO_REPOSICION);
        assertThat(de("APORTE_FONDO_GARANTIA", true)).isEqualTo(DestinoDelCobro.FONDO_APORTE);
        assertThat(DestinoDelCobro.FONDO_REPOSICION.esDelFondo()).isTrue();
        assertThat(DestinoDelCobro.FONDO_APORTE.cuentaLogica).isEqualTo("FONDO_DEL_GRUPO");
        assertThat(de(null, true)).isEqualTo(DestinoDelCobro.GRUPO);
        assertThat(de("OTRO", true)).isEqualTo(DestinoDelCobro.GRUPO);
    }

    @Test
    @DisplayName("apagado: todo queda como antes; solo el recargo por mora va al fondo")
    void apagadoComoAntes() {
        for (String tipo : new String[] {"REPOSICION_COBERTURA", "APORTE_FONDO_GARANTIA", "APORTE_PERIODICO", null}) {
            assertThat(de(tipo, false)).isEqualTo(DestinoDelCobro.GRUPO);
        }
        assertThat(de("RECARGO_MORA", false)).isEqualTo(DestinoDelCobro.FONDO_GARANTIA);
        assertThat(DestinoDelCobro.de(Optional.of("RECARGO_MORA"), Optional.of(true), false))
                .isEqualTo(DestinoDelCobro.QUIEN_ESPERO);
    }
}
