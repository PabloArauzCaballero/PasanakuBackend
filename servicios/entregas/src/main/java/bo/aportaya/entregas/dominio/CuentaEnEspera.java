package bo.aportaya.entregas.dominio;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * CU-18 · una cuenta destino que espera la decision de un operador. Sin documento ni numero completo.
 *
 * @param enEsperaDesde nula en las cuentas anteriores a guardar esta fecha
 * @param motivoNoPuedeDecidir TITULAR o LA_RECHAZO si quien mira no puede decidirla; nulo si puede
 */
public record CuentaEnEspera(
        UUID cuentaId,
        UUID titularId,
        String estado,
        String entidadFinanciera,
        String tipoCuenta,
        String moneda,
        String numeroEnmascarado,
        String titularNombre,
        OffsetDateTime enEsperaDesde,
        String motivoNoPuedeDecidir) {}
