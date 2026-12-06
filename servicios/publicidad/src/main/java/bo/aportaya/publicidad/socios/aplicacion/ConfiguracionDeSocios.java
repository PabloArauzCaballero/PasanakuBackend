package bo.aportaya.publicidad.socios.aplicacion;

import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Los parametros del lote L1 que son POLITICA, no constantes (invariante 10): que documentos son obligatorios en el
 * expediente KYB (A2-1, a confirmar con legal), que nivel de KYC cuenta como «aprobado» para el representante (L1-A1) y
 * desde donde se sirven las imagenes de producto (L1-B5). Falla al arrancar si un valor no es valido.
 */
@Component
public class ConfiguracionDeSocios {

    private static final Set<String> DOCUMENTOS = Set.of("NIT", "MATRICULA_SEPREC", "PODER_REPRESENTANTE", "OTRO");
    private static final List<String> NIVELES = List.of("NINGUNO", "BASICO", "INTERMEDIO", "COMPLETO");

    private final List<String> documentosObligatorios;
    private final String nivelKycMinimo;
    private final String urlImagenes;

    public ConfiguracionDeSocios(
            @Value("${aportaya.socios.kyb.documentos-obligatorios}") List<String> documentosObligatorios,
            @Value("${aportaya.socios.kyb.nivel-kyc-minimo}") String nivelKycMinimo,
            @Value("${aportaya.socios.productos.url-imagenes:}") String urlImagenes) {
        for (String d : documentosObligatorios) {
            if (!DOCUMENTOS.contains(d.trim())) {
                throw new IllegalStateException("aportaya.socios.kyb.documentos-obligatorios: tipo desconocido " + d);
            }
        }
        if (!NIVELES.contains(nivelKycMinimo)) {
            throw new IllegalStateException(
                    "aportaya.socios.kyb.nivel-kyc-minimo: nivel desconocido " + nivelKycMinimo);
        }
        this.documentosObligatorios =
                documentosObligatorios.stream().map(String::trim).toList();
        this.nivelKycMinimo = nivelKycMinimo;
        this.urlImagenes = urlImagenes == null ? "" : urlImagenes.trim();
    }

    public List<String> documentosObligatorios() {
        return documentosObligatorios;
    }

    /** Si el nivel informado por identidad alcanza el minimo configurado. */
    public boolean kycAlcanza(String nivel) {
        int i = NIVELES.indexOf(nivel);
        return i >= 0 && i >= NIVELES.indexOf(nivelKycMinimo);
    }

    /** Base desde la que se sirve una imagen de producto; vacia = no hay URL publica (imagenUrl null). */
    public String urlImagenes() {
        return urlImagenes;
    }
}
