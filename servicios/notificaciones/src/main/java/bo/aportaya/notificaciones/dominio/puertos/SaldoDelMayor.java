package bo.aportaya.notificaciones.dominio.puertos;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

/**
 * D-16: el saldo que dice la plantilla de «entrega acreditada» sale del MAYOR (regla 91.1.5), se le pregunta a
 * {@code nucleo-financiero}; nunca se calcula acá.
 *
 * <p>Contrato propuesto: {@code contratos/pactos/nucleo-financiero-notificaciones-saldo-consulta.json}
 * ({@code GET /billetera/usuarios/{usuarioId}/saldo-disponible?moneda=} con la credencial
 * {@code SERVICIO_NOTIFICACIONES}). Hoy el saldo existe solo por {@code cuentaId} y para su titular.
 */
public interface SaldoDelMayor {

    /**
     * @return vacío si el usuario no tiene billetera en esa moneda (404)
     * @throws DuenoNoDisponible si nucleo-financiero no contesta
     * @throws RespuestaFueraDeContrato si contesta algo que no cumple el pacto
     */
    Optional<Saldo> disponible(UUID usuarioId, String moneda, UUID correlacion);

    record Saldo(BigDecimal monto, String moneda) {}
}
