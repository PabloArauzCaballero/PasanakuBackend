package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.nucleofinanciero.dominio.CierreDeClave.Hecha;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/** R-BIL-58 · las claves cerradas, y lo que hizo cada clave. Se usa como sistema: el alcance ya dice de quien es. */
@Component
public class ClaveCerradaRepositorio {

    /** El candado de la operacion, sin esperar: falso si esta corriendo ahora. */
    public boolean tomar(DSLContext dsl, AlcanceDeClave alcance) {
        return BloqueoDeIdempotencia.intentar(dsl, alcance);
    }

    public Optional<Hecha> retiro(DSLContext dsl, UUID cuentaId, String clave) {
        return dsl.fetchOptional(
                        """
                        SELECT id, estado, monto_solicitado AS monto, moneda, solicitada_en AS hecha_en
                          FROM nucleo_financiero.orden_retiro WHERE cuenta_billetera_id = ? AND clave_idempotencia = ?
                        """,
                        cuentaId,
                        clave)
                .map(ClaveCerradaRepositorio::hecha);
    }

    public Optional<Hecha> transaccion(DSLContext dsl, UUID iniciadaPor, String origenTipo, String clave) {
        return dsl.fetchOptional(
                        """
                        SELECT id, estado, monto_total AS monto, moneda, ocurrida_en AS hecha_en
                          FROM nucleo_financiero.transaccion_billetera
                         WHERE COALESCE(iniciada_por, '00000000-0000-0000-0000-000000000000'::uuid) = ?
                           AND origen_tipo = ? AND clave_idempotencia = ?
                        """,
                        iniciadaPor,
                        origenTipo,
                        clave)
                .map(ClaveCerradaRepositorio::hecha);
    }

    /** Repetir el cierre no cambia nada. La base rechaza cerrar la de algo que ya existe. */
    public void cerrar(DSLContext dsl, AlcanceDeClave alcance, UUID quien) {
        dsl.execute(
                """
                INSERT INTO nucleo_financiero.clave_cerrada (recurso, alcance, clave_idempotencia, cerrada_por, cerrada_en)
                VALUES (?, ?, ?, ?, clock_timestamp())
                ON CONFLICT (recurso, alcance, clave_idempotencia) DO NOTHING
                """,
                alcance.recurso(),
                alcance.dueno(),
                alcance.clave(),
                quien);
    }

    private static Hecha hecha(Record f) {
        return new Hecha(
                f.get("id", UUID.class),
                f.get("estado", String.class),
                Dinero.de(
                        f.get("monto", BigDecimal.class),
                        Moneda.valueOf(f.get("moneda", String.class).strip())),
                f.get("hecha_en", OffsetDateTime.class));
    }
}
