package bo.aportaya.garantia.infraestructura;

import bo.aportaya.plataforma.dominio.Dinero;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** Lo que el aporte al fondo del modelo A lee y escribe aparte de {@link FondoRepositorio}. */
@Component
public class AporteDelFondoRepositorio {

    public record Anotado(UUID fondoId, UUID participanteId, BigDecimal monto) {}

    public Optional<Anotado> porClave(DSLContext dsl, String clave) {
        return dsl.fetchOptional(
                        """
                        SELECT fondo_id, referencia_id, monto FROM garantia.movimiento_fondo
                         WHERE clave_idempotencia = ? AND tipo = 'APORTE_PERIODICO'
                        """,
                        clave)
                .map(f -> new Anotado(
                        f.get("fondo_id", UUID.class),
                        f.get("referencia_id", UUID.class),
                        f.get("monto", BigDecimal.class)));
    }

    /** Suma (o, en negativo, resta) al saldo y a lo aportado, con la version leida. */
    public boolean moverAporte(DSLContext dsl, UUID fondoId, Dinero delta, int versionLeida) {
        return dsl.execute(
                        """
                        UPDATE garantia.fondo_garantia
                           SET saldo_disponible = saldo_disponible + ?, total_aportado = total_aportado + ?,
                               version = version + 1
                         WHERE id = ? AND version = ?
                        """,
                        delta.monto(),
                        delta.monto(),
                        fondoId,
                        versionLeida)
                == 1;
    }

    /** Desde cuando se le calcula el aporte a este grupo: el nivel de la persona se mide ahi, no en cada cuota. */
    public Optional<OffsetDateTime> primerCalculo(DSLContext dsl, UUID grupoId, String tipoDeEvento) {
        return Optional.ofNullable(dsl.fetchOne(
                        """
                        SELECT min(ocurrido_en) FROM garantia.evento_dominio
                         WHERE tipo = ? AND payload ->> 'grupoId' = ?
                        """,
                        tipoDeEvento,
                        grupoId.toString())
                .get(0, OffsetDateTime.class));
    }
}
