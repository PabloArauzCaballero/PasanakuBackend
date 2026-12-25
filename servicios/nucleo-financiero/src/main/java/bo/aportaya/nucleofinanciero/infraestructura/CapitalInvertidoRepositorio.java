package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

/**
 * CU-12 · cuanto capital de UNA orden de inversion sigue en la custodia, segun el libro. La custodia es una cuenta comun: su
 * saldo no dice de quien es la plata (R-BIL-39).
 */
@Repository
public class CapitalInvertidoRepositorio {

    /** Vacio si esa orden nunca se debito en esa moneda. Lectura de sistema: quien llama ya exigio la identidad de servicio. */
    public Optional<Capital> de(DSLContext dsl, UUID ordenInversionId, Moneda moneda) {
        return Datos.comoSistema(dsl, () -> dsl.fetchOptional(
                        """
                        SELECT c.usuario_id,
                               i.monto_total - COALESCE((
                                 SELECT SUM(r.monto_total) FROM nucleo_financiero.transaccion_billetera r
                                  WHERE r.tipo = 'RESCATE_INVERSION' AND r.estado = 'APLICADA'
                                    AND r.orden_inversion_id = i.origen_id AND r.moneda = i.moneda), 0) AS queda
                          FROM nucleo_financiero.transaccion_billetera i
                          JOIN nucleo_financiero.movimiento_billetera m ON m.transaccion_id = i.id AND m.sentido = 'DEBITO'
                          JOIN nucleo_financiero.cuenta_billetera c ON c.id = m.cuenta_billetera_id
                         WHERE i.tipo = 'INVERSION' AND i.estado = 'APLICADA' AND i.origen_id = ? AND i.moneda = ?
                        """,
                        ordenInversionId,
                        moneda.name())
                .map(f -> new Capital(
                        f.get("usuario_id", UUID.class), Dinero.de(f.get("queda", BigDecimal.class), moneda))));
    }

    public record Capital(UUID titularId, Dinero queda) {}
}
