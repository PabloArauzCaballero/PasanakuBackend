package bo.aportaya.kyc.aplicacion;

import bo.aportaya.plataforma.dominio.HuellasDeDocumento;
import bo.aportaya.plataforma.dominio.HuellasDeDocumento.Huella;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Condicion 125 · las huellas de identidad y de kyc solo se pueden comparar si las dos salieron de la misma clave. Con claves
 * distintas nada falla: cada comparacion contesta «no se sabe» y nadie se entera. Aca se cuenta, y la cuenta tiene alarma
 * (ALR-78). El identificador de la clave es un resumen de ella: no permite recuperarla.
 */
@Component
public class ControlDeHuellas {

    static final String SIN_PAREJA = "aportaya.kyc.huella.sin_comparar_total";
    static final String COMPARACIONES = "aportaya.kyc.comparaciones_total";

    private final MeterRegistry metricas;
    private final HuellasDeDocumento huellas;

    public ControlDeHuellas(
            MeterRegistry metricas, @Value("${aportaya.seguridad.clave-huella-documento:}") String clave) {
        this.metricas = metricas;
        this.huellas = new HuellasDeDocumento(clave);
    }

    /** La huella que mando identidad con un documento del alta; nula si no mando ninguna. */
    public void recibida(Huella huella) {
        var propia = huellas.claveId();
        if (propia.isEmpty()) {
            return;
        }
        if (huella == null) {
            contar(SIN_PAREJA, "motivo", "sin_huella");
        } else if (!propia.get().equals(huella.claveId())) {
            contar(SIN_PAREJA, "motivo", "otra_clave");
        }
    }

    public void comparada(CompararDocumento.Resultado resultado) {
        contar(COMPARACIONES, "resultado", resultado.name());
    }

    private void contar(String metrica, String etiqueta, String valor) {
        Counter.builder(metrica).tag(etiqueta, valor).register(metricas).increment();
    }
}
