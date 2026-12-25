package bo.aportaya.aportes.infraestructura;

import bo.aportaya.aportes.dominio.ProveedorQueEspera;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/** R-TAR-31 · los proveedores de pago dados de alta que esperan a la segunda persona, y su rechazo. */
@Component
public class ProveedoresPorActivarRepositorio {

    /** Los de antes de guardar la fecha y el motivo no se aprueban a ciegas: no se listan. */
    public List<ProveedorQueEspera> pendientes(
            DSLContext dsl, OffsetDateTime despuesDe, UUID despuesDeId, int cuantos) {
        return dsl.fetch(
                        """
                        SELECT id, codigo, nombre, tipo, url_base, comision_fija::text AS comision_fija,
                               comision_porcentual::text AS comision_porcentual, soporta_webhook,
                               soporta_consulta_estado, prioridad, creado_por, creado_en, motivo
                          FROM aportes.proveedor_pago
                         WHERE NOT activo AND rechazado_por IS NULL
                           AND creado_por IS NOT NULL AND creado_en IS NOT NULL AND motivo IS NOT NULL
                           AND (?::timestamptz IS NULL OR (creado_en, id) > (?::timestamptz, ?::uuid))
                         ORDER BY creado_en, id
                         LIMIT ?
                        """,
                        despuesDe,
                        despuesDe,
                        despuesDeId,
                        cuantos)
                .map(ProveedoresPorActivarRepositorio::pendiente);
    }

    /** La precondicion va en la escritura: solo uno apagado y sin decidir. */
    public boolean rechazar(DSLContext dsl, UUID id, UUID quien, String motivo, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        UPDATE aportes.proveedor_pago
                           SET rechazado_por = ?, rechazado_en = ?::timestamptz, motivo_rechazo = ?
                         WHERE id = ? AND NOT activo AND rechazado_por IS NULL
                        """,
                        quien,
                        ahora,
                        motivo,
                        id)
                == 1;
    }

    private static ProveedorQueEspera pendiente(Record f) {
        return new ProveedorQueEspera(
                f.get("id", UUID.class),
                f.get("codigo", String.class),
                f.get("nombre", String.class),
                f.get("tipo", String.class),
                f.get("url_base", String.class),
                f.get("comision_fija", String.class),
                f.get("comision_porcentual", String.class),
                f.get("soporta_webhook", Boolean.class),
                f.get("soporta_consulta_estado", Boolean.class),
                f.get("prioridad", Integer.class),
                f.get("creado_por", UUID.class),
                f.get("creado_en", OffsetDateTime.class).withOffsetSameInstant(ZoneOffset.UTC),
                f.get("motivo", String.class));
    }
}
