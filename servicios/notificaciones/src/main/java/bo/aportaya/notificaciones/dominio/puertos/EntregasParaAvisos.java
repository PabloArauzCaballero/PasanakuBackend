package bo.aportaya.notificaciones.dominio.puertos;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

/**
 * D-16: a quién se le acreditó una entrega y cuánto neto se le pagó se le PREGUNTA a {@code entregas}, su dueño.
 *
 * <p>Contrato propuesto: {@code contratos/pactos/entregas-notificaciones-entrega-consulta.json}
 * ({@code GET /entregas/{entregaId}/aviso} con la credencial {@code SERVICIO_NOTIFICACIONES}). El endpoint NO existe
 * todavía del lado productor.
 */
public interface EntregasParaAvisos {

    /**
     * @return vacío si entregas responde que no existe (404)
     * @throws DuenoNoDisponible si entregas no contesta
     * @throws RespuestaFueraDeContrato si contesta algo que no cumple el pacto
     */
    Optional<Entrega> entrega(UUID entregaId, UUID correlacion);

    /** @param neto lo que se le pagó al beneficiario, con su moneda; nunca negativo */
    record Entrega(UUID entregaId, UUID grupoId, UUID usuarioId, int turno, BigDecimal neto, String moneda) {}
}
