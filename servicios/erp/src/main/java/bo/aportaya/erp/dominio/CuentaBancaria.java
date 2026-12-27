package bo.aportaya.erp.dominio;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/**
 * La cuenta donde cobra un proveedor, como se muestra: del numero, solo sus ultimos cuatro digitos.
 *
 * @param estado PENDIENTE, EN_ESPERA, VIGENTE, REEMPLAZADA o DESCARTADA
 */
public record CuentaBancaria(
        UUID id,
        Datos datos,
        String enmascarado,
        String estado,
        OffsetDateTime propuestaEn,
        boolean propuestaPorLaSesion,
        Optional<OffsetDateTime> pagableDesde) {

    public record Datos(String entidad, String tipo, String moneda, String motivo) {}

    /** El numero, como se guarda: cifrado, y enmascarado para mostrarlo. */
    public record Protegido(String cifrado, int versionLlave, String enmascarado) {}
}
