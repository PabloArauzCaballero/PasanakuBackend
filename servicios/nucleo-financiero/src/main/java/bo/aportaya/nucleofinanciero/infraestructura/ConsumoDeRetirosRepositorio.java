package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.nucleofinanciero.dominio.VentanaDeLimite.Rango;
import bo.aportaya.plataforma.datos.Datos;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * Lo retirado en una ventana, sumado de {@code orden_retiro}: cuenta desde que se pide y deja de contar si se rechaza o se reversa.
 * Corre como sistema: es contabilidad del limite, y en la cuenta de un negocio la politica de fila no le muestra la orden a nadie.
 */
@Component
public class ConsumoDeRetirosRepositorio {

    public record Pedidos(BigDecimal monto, int cantidad) {}

    public Pedidos pedidos(DSLContext dsl, UUID cuentaId, Rango rango) {
        return Datos.comoSistema(dsl, () -> dsl.fetchSingle(
                        """
                        SELECT COALESCE(SUM(monto_solicitado), 0) AS monto, count(*)::int AS cantidad
                          FROM nucleo_financiero.orden_retiro
                         WHERE cuenta_billetera_id = ? AND estado NOT IN ('BORRADOR', 'RECHAZADA', 'REVERSADA')
                           AND solicitada_en BETWEEN ?::timestamptz AND ?::timestamptz
                        """,
                        cuentaId,
                        rango.inicio(),
                        rango.fin())
                .map(f -> new Pedidos(f.get("monto", BigDecimal.class), f.get("cantidad", Integer.class))));
    }

    public void anotar(DSLContext dsl, UUID cuentaId, UUID limiteId, Rango rango, OffsetDateTime ahora) {
        var usado = pedidos(dsl, cuentaId, rango);
        Datos.comoSistema(
                dsl,
                () -> dsl.execute(
                        """
                        INSERT INTO nucleo_financiero.consumo_limite
                            (id, cuenta_billetera_id, limite_id, ventana_inicio, ventana_fin, monto_acumulado,
                             cantidad_acumulada, actualizado_en)
                        VALUES (gen_random_uuid(), ?, ?, ?::timestamptz, ?::timestamptz, ?, ?, ?::timestamptz)
                        ON CONFLICT (cuenta_billetera_id, limite_id, ventana_inicio) DO UPDATE
                           SET monto_acumulado = EXCLUDED.monto_acumulado,
                               cantidad_acumulada = EXCLUDED.cantidad_acumulada,
                               actualizado_en = EXCLUDED.actualizado_en
                        """,
                        cuentaId,
                        limiteId,
                        rango.inicio(),
                        rango.fin(),
                        usado.monto(),
                        usado.cantidad(),
                        ahora));
    }

    public OffsetDateTime pedidaEn(DSLContext dsl, UUID ordenId) {
        return dsl.fetchSingle("SELECT solicitada_en FROM nucleo_financiero.orden_retiro WHERE id = ?", ordenId)
                .get(0, OffsetDateTime.class);
    }

    /** Las cuentas con algun retiro pedido desde esa fecha, de a tramos. */
    public List<UUID> cuentasConRetiros(DSLContext dsl, OffsetDateTime desde, Optional<UUID> despuesDe, int cuantas) {
        return Datos.comoSistema(dsl, () -> dsl.fetch(
                        """
                        SELECT DISTINCT cuenta_billetera_id FROM nucleo_financiero.orden_retiro
                         WHERE solicitada_en >= ?::timestamptz AND (?::uuid IS NULL OR cuenta_billetera_id > ?::uuid)
                         ORDER BY cuenta_billetera_id LIMIT ?
                        """,
                        desde,
                        despuesDe.orElse(null),
                        despuesDe.orElse(null),
                        cuantas)
                .map(f -> f.get(0, UUID.class)));
    }
}
