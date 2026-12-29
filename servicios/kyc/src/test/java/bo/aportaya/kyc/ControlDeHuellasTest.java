package bo.aportaya.kyc;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.kyc.aplicacion.CompararDocumento.Resultado;
import bo.aportaya.kyc.aplicacion.ControlDeHuellas;
import bo.aportaya.plataforma.dominio.DocumentoNormalizado;
import bo.aportaya.plataforma.dominio.HuellasDeDocumento;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 125 · se cuenta lo que no se puede comparar. Claves y numeros sinteticos. */
class ControlDeHuellasTest {

    private static final String CLAVE = "clave-sintetica-de-kyc-de-32-o-mas-letras";
    private static final String OTRA = "clave-sintetica-de-identidad-distinta-000";

    private final SimpleMeterRegistry metricas = new SimpleMeterRegistry();

    private static HuellasDeDocumento.Huella huella(String clave) {
        return new HuellasDeDocumento(clave)
                .de(DocumentoNormalizado.de("9990001", "LP", null))
                .orElseThrow();
    }

    private double sinComparar(String motivo) {
        var contador = metricas.find("aportaya.kyc.huella.sin_comparar_total")
                .tag("motivo", motivo)
                .counter();
        return contador == null ? 0 : contador.count();
    }

    @Test
    @DisplayName("Dado identidad y kyc con claves distintas · Cuando llega un documento del alta · Entonces se cuenta;"
            + " con la misma clave no")
    void otraClave() {
        var control = new ControlDeHuellas(metricas, CLAVE);
        control.recibida(huella(CLAVE));
        assertThat(sinComparar("otra_clave")).isZero();
        control.recibida(huella(OTRA));
        control.recibida(null);
        assertThat(sinComparar("otra_clave")).isEqualTo(1);
        assertThat(sinComparar("sin_huella")).isEqualTo(1);
    }

    @Test
    @DisplayName("límite: sin clave propia no se cuenta nada del alta; las comparaciones se cuentan por resultado")
    void comparaciones() {
        var control = new ControlDeHuellas(metricas, "");
        control.recibida(null);
        control.recibida(huella(OTRA));
        assertThat(metricas.getMeters()).isEmpty();
        control.comparada(Resultado.SIN_COMPARAR);
        control.comparada(Resultado.SIN_COMPARAR);
        assertThat(metricas.find("aportaya.kyc.comparaciones_total")
                        .tag("resultado", "SIN_COMPARAR")
                        .counter()
                        .count())
                .isEqualTo(2);
    }
}
