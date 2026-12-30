package bo.aportaya.publicidad.socios.aplicacion;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Los parametros del lote L1 que son POLITICA, no constantes (invariante 10): que documentos son obligatorios en el
 * expediente KYB (A2-1, a confirmar con legal). El nivel de identidad del representante NO es configurable: es el mas
 * alto del modelo (decision del dueno, 2026-12-30). Falla al arrancar si un valor no es valido.
 */
@Component
public class ConfiguracionDeSocios {

    /** El cien por ciento: el todo, no un umbral. */
    private static final BigDecimal EL_TOTAL = BigDecimal.TEN.pow(2);

    private static final Set<String> DOCUMENTOS = Set.of("NIT", "MATRICULA_SEPREC", "PODER_REPRESENTANTE", "OTRO");
    /** El mas alto de {@code identidad.usuario.nivel_kyc}; kyc lo otorga al aprobar una verificacion AVANZADO. */
    private static final String NIVEL_DEL_REPRESENTANTE = "COMPLETO";

    private final List<String> documentosObligatorios;
    private final BigDecimal umbralDeParticipacion;
    private final boolean admiteListasSimuladas;

    public ConfiguracionDeSocios(
            @Value("${aportaya.socios.kyb.documentos-obligatorios}") List<String> documentosObligatorios,
            @Value("${aportaya.socios.kyb.umbral-participacion}") BigDecimal umbralDeParticipacion,
            @Value("#{environment.acceptsProfiles(T(org.springframework.core.env.Profiles)"
                            + ".of('(local | test) & !production & !staging'))}")
                    boolean admiteListasSimuladas) {
        if (umbralDeParticipacion.signum() <= 0 || umbralDeParticipacion.compareTo(EL_TOTAL) > 0) {
            throw new IllegalStateException("aportaya.socios.kyb.umbral-participacion: va de 0 a 100");
        }
        this.umbralDeParticipacion = umbralDeParticipacion;
        this.admiteListasSimuladas = admiteListasSimuladas;
        for (String d : documentosObligatorios) {
            if (!DOCUMENTOS.contains(d.trim())) {
                throw new IllegalStateException("aportaya.socios.kyb.documentos-obligatorios: tipo desconocido " + d);
            }
        }
        this.documentosObligatorios =
                documentosObligatorios.stream().map(String::trim).toList();
    }

    public List<String> documentosObligatorios() {
        return documentosObligatorios;
    }

    /** Si el nivel informado por identidad es el que se le exige a quien representa a un negocio. */
    public boolean kycAlcanza(String nivel) {
        return NIVEL_DEL_REPRESENTANTE.equals(nivel);
    }

    /** Desde que porcentaje un socio de la empresa es beneficiario final (D.S. 4904, art. 17: 20). */
    public BigDecimal umbralDeParticipacion() {
        return umbralDeParticipacion;
    }

    /** Si un control hecho contra listas inventadas alcanza para aprobar. Lo da el perfil, no una variable. */
    public boolean admiteListasSimuladas() {
        return admiteListasSimuladas;
    }
}
