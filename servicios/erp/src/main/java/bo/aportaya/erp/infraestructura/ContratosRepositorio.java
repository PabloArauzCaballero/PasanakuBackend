package bo.aportaya.erp.infraestructura;

import bo.aportaya.erp.dominio.AltaDeContrato;
import bo.aportaya.erp.dominio.ContratoRegistrado;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** Los contratos con proveedores. Append-only: un cambio es un contrato nuevo que reemplaza al anterior. */
@Component
public class ContratosRepositorio {

    public UUID registrar(DSLContext dsl, AltaDeContrato alta, UUID quien) {
        UUID id = UUID.randomUUID();
        dsl.execute(
                """
                INSERT INTO erp.contrato_con_proveedor
                    (id, tercero_comercial_id, numero, objeto, fecha_inicio, fecha_fin, monto, moneda, reemplaza_a,
                     registrado_por)
                VALUES (?::uuid, ?::uuid, ?, ?, ?::date, ?::date, ?::numeric, ?, ?::uuid, ?::uuid)
                """,
                id,
                alta.terceroId(),
                alta.numero(),
                alta.objeto(),
                alta.inicio(),
                alta.fin(),
                alta.monto(),
                alta.moneda(),
                alta.reemplazaA(),
                quien);
        return id;
    }

    public boolean esProveedor(DSLContext dsl, UUID terceroId) {
        return dsl.fetchOptional(
                        "SELECT 1 FROM erp.tercero_comercial WHERE id = ?::uuid AND tipo IN ('PROVEEDOR', 'AMBOS')",
                        terceroId)
                .isPresent();
    }

    /** Los que terminan antes primero y los reemplazados al final, hasta el limite pedido. */
    public List<ContratoRegistrado> todos(DSLContext dsl, int limite) {
        return dsl.fetch(
                        """
                SELECT c.id, c.tercero_comercial_id, t.razon_social, c.numero, c.objeto, c.fecha_inicio, c.fecha_fin,
                       c.monto, c.moneda,
                       EXISTS (SELECT 1 FROM erp.contrato_con_proveedor n WHERE n.reemplaza_a = c.id) AS reemplazado
                  FROM erp.contrato_con_proveedor c
                  JOIN erp.tercero_comercial t ON t.id = c.tercero_comercial_id
                 ORDER BY reemplazado, c.fecha_fin, c.id
                 LIMIT ?
                """,
                        limite)
                .map(f -> new ContratoRegistrado(
                        f.get("id", UUID.class),
                        new AltaDeContrato(
                                f.get("tercero_comercial_id", UUID.class),
                                f.get("numero", String.class),
                                f.get("objeto", String.class),
                                f.get("fecha_inicio", LocalDate.class),
                                f.get("fecha_fin", LocalDate.class),
                                f.get("monto", BigDecimal.class),
                                f.get("moneda", String.class),
                                null),
                        f.get("razon_social", String.class),
                        f.get("reemplazado", Boolean.class)));
    }
}
