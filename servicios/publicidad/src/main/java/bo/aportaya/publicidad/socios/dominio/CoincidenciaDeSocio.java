package bo.aportaya.publicidad.socios.dominio;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Una coincidencia en listas que espera a cumplimiento (E7, CU-143): del negocio con su representante, o de un beneficiario final.
 *
 * @param confirmada ya se resolvio que si es: el negocio esta frenado hasta que cumplimiento lo libere
 * @param porAclarar cumplimiento la confirmo y aca no hay un control que la respalde: no se sabe a quien nombra
 * @param esperaDatos el expediente esta observado con un motivo: alguien le debe algo a quien decide
 * @param intervine quien mira abrio, cargo o envio este expediente, o es parte del negocio: no puede decidir
 */
public record CoincidenciaDeSocio(
        UUID cribadoId,
        UUID socioId,
        String razonSocial,
        boolean delNegocio,
        String nombre,
        String documento,
        boolean confirmada,
        boolean porAclarar,
        boolean esperaDatos,
        boolean intervine,
        boolean laConfirme,
        boolean listasSimuladas,
        OffsetDateTime desde) {

    public String documentoEnmascarado() {
        return "***" + documento.substring(Math.max(0, documento.length() - 3));
    }
}
