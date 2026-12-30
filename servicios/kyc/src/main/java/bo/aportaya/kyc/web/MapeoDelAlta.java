package bo.aportaya.kyc.web;

import bo.aportaya.kyc.dominio.DocumentoDeIdentidad;
import bo.aportaya.kyc.web.generado.modelo.Documento;
import bo.aportaya.kyc.web.generado.modelo.DocumentoDelAlta;
import bo.aportaya.plataforma.dominio.HuellasDeDocumento;

/**
 * Del cuerpo al documento del dominio: traduce, sin logica de negocio.
 *
 * <p>H4.S3.M4: es la mitad de kyc del {@code MapeoDelAlta} de identidad ({@code documentoDe} y {@code numeroCifradoDe},
 * que usa {@code iniciarVerificacion}), mas el documento que identidad reenvia del alta, que ya llega hasheado y
 * cifrado: kyc no vuelve a ver el numero.
 */
final class MapeoDelAlta {

    private MapeoDelAlta() {}

    /** El documento del contrato al del dominio. */
    static DocumentoDeIdentidad documentoDe(Documento documento, String pimienta, HuellasDeDocumento huellas) {
        return DocumentoDeIdentidad.de(
                        DocumentoDeIdentidad.Tipo.valueOf(
                                tipoDelModelo(documento.getTipo().getValue())),
                        documento.getNumero(),
                        pimienta,
                        "BO",
                        // La extension solo la lleva el CI; el contrato la deja opcional
                        // porque depende del tipo, y el dominio es el que la exige.
                        documento.getLugarExpedicion() == null
                                ? null
                                : documento.getLugarExpedicion().getValue(),
                        documento.getFechaExpiracion())
                .conHuella(huellas, documento.getNumero());
    }

    /** El cifrado real lo hace el adaptador de archivos; aca la frontera. */
    static String numeroCifradoDe(DocumentoDeIdentidad documento) {
        return "cifrado:" + documento.hashNumero();
    }

    /** El documento que reenvia identidad: ya trae el hash con pimienta y el numero cifrado (AMB-F11). */
    static DocumentoDeIdentidad documentoDelAlta(DocumentoDelAlta cuerpo) {
        return new DocumentoDeIdentidad(
                DocumentoDeIdentidad.Tipo.valueOf(cuerpo.getTipo().getValue()),
                cuerpo.getHashNumero(),
                cuerpo.getPaisEmision(),
                cuerpo.getLugarExpedicion() == null
                        ? null
                        : cuerpo.getLugarExpedicion().getValue(),
                cuerpo.getFechaExpiracion(),
                // Las tres o ninguna: una huella sin su clave no se puede comparar.
                cuerpo.getHuellaNumero() == null || cuerpo.getHuellaClave() == null
                        ? null
                        : new HuellasDeDocumento.Huella(
                                cuerpo.getHuellaNumero(), cuerpo.getHuellaCompleta(), cuerpo.getHuellaClave()));
    }

    /** El contrato dice {@code CEX}; el {@code .puml} dice {@code CARNET_EXTRANJERIA}. */
    private static String tipoDelModelo(String tipoDelContrato) {
        return "CEX".equals(tipoDelContrato) ? "CARNET_EXTRANJERIA" : tipoDelContrato;
    }
}
