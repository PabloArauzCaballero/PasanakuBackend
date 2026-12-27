package bo.aportaya.publicidad.socios.aplicacion;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Los parametros del lote L1 que son POLITICA, no constantes (invariante 10): que documentos son obligatorios en el
 * expediente KYB (A2-1, a confirmar con legal) y que nivel de KYC cuenta como «aprobado» para el representante (L1-A1).
 * Falla al arrancar si un valor no es valido.
 */
@Component
public class ConfiguracionDeSocios {

    /** El cien por ciento: el todo, no un umbral. */
    private static final BigDecimal EL_TOTAL = BigDecimal.TEN.pow(2);

    private static final Set<String> DOCUMENTOS = Set.of("NIT", "MATRICULA_SEPREC", "PODER_REPRESENTANTE", "OTRO");
    private static final List<String> NIVELES = List.of("NINGUNO", "BASICO", "INTERMEDIO", "COMPLETO");
    /** El mas alto que da kyc al aprobar documento, fotos y revision; ningun proceso otorga los siguientes. */
    private static final String NIVEL_QUE_OTORGA_KYC = "BASICO";

    private static final Logger REGISTRO = LoggerFactory.getLogger(ConfiguracionDeSocios.class);

    private final List<String> documentosObligatorios;
    private final String nivelKycMinimo;
    private final BigDecimal umbralDeParticipacion;
    private final boolean admiteListasSimuladas;

    public ConfiguracionDeSocios(
            @Value("${aportaya.socios.kyb.documentos-obligatorios}") List<String> documentosObligatorios,
            @Value("${aportaya.socios.kyb.nivel-kyc-minimo}") String nivelKycMinimo,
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
        if (!NIVELES.contains(nivelKycMinimo)) {
            throw new IllegalStateException(
                    "aportaya.socios.kyb.nivel-kyc-minimo: nivel desconocido " + nivelKycMinimo);
        }
        if (NIVELES.indexOf(nivelKycMinimo) > NIVELES.indexOf(NIVEL_QUE_OTORGA_KYC)) {
            REGISTRO.warn(
                    "SOCIOS_KYB_NIVEL_KYC_MINIMO pide {} y kyc otorga hasta {}: nadie puede ser representante legal y ningun negocio nuevo se aprueba. Poner {}.",
                    nivelKycMinimo,
                    NIVEL_QUE_OTORGA_KYC,
                    NIVEL_QUE_OTORGA_KYC);
        }
        this.documentosObligatorios =
                documentosObligatorios.stream().map(String::trim).toList();
        this.nivelKycMinimo = nivelKycMinimo;
    }

    public List<String> documentosObligatorios() {
        return documentosObligatorios;
    }

    /** Si el nivel informado por identidad alcanza el minimo configurado. */
    public boolean kycAlcanza(String nivel) {
        int i = NIVELES.indexOf(nivel);
        return i >= 0 && i >= NIVELES.indexOf(nivelKycMinimo);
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
