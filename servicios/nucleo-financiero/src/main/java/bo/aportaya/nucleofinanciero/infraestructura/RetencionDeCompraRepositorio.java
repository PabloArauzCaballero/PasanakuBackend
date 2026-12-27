package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.nucleofinanciero.dominio.RetencionDeCompra;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** CU-139 (condicion 181) · el saldo apartado para una compra, buscado por la compra. */
@Component
public class RetencionDeCompraRepositorio {

    /** La ultima, si hubiera mas de una. */
    public Optional<RetencionDeCompra> de(DSLContext dsl, UUID compraId) {
        return dsl.fetchOptional(
                        """
                        SELECT id, estado, expira_en FROM nucleo_financiero.retencion_saldo
                         WHERE motivo = 'COMPRA_A_ALIADO' AND referencia_tipo = 'COMPRA_A_ALIADO' AND referencia_id = ?
                         ORDER BY creada_en DESC, id LIMIT 1
                        """,
                        compraId)
                .map(f -> new RetencionDeCompra(
                        f.get("id", UUID.class),
                        f.get("estado", String.class),
                        Optional.ofNullable(f.get("expira_en", OffsetDateTime.class))));
    }
}
