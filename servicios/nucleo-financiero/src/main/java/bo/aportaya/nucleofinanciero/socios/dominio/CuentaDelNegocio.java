package bo.aportaya.nucleofinanciero.socios.dominio;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/**
 * La cuenta bancaria del negocio de un socio (CU-149) sobre {@code instrumento_fondeo}: la fila con
 * {@code socio_comercial_id} y {@code usuario_id} NULL. Nunca el numero: solo su hash con pimienta y el enmascarado.
 */
public record CuentaDelNegocio(
        UUID id,
        UUID socioId,
        String entidadFinanciera,
        String enmascarado,
        String titularNombre,
        boolean titularCoincide,
        String moneda,
        String estadoVerificacion,
        Optional<OffsetDateTime> bloqueadoHasta,
        Optional<OffsetDateTime> verificadoEn) {

    public boolean verificada() {
        return "VERIFICADO".equals(estadoVerificacion);
    }
}
