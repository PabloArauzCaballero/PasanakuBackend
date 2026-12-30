package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * R-BIL-51 · el unico lugar donde se anota que un movimiento volvio, por la via que sea. Que entre todas no se pase de su importe
 * lo impone la base al insertar; aca se pregunta antes para rechazar con un motivo.
 */
@Component
public class DevolucionRepositorio {

    /** Un aporte de una persona a un grupo y lo que queda de el despues de sus reembolsos y reversos. */
    public record AporteVigente(UUID aporteId, UUID pagoId, Dinero queda, boolean conRestitucion) {}

    /**
     * Los aportes que todavia no se cerraron de esa participacion en el grupo. Va por participacion y no por persona: quien se va y
     * vuelve tiene dos, y con la segunda pudo cobrar. Los aportes de antes no dicen cual es: entran solo si {@code esLaUnica}.
     * Se llama con la billetera del grupo tomada.
     */
    public List<AporteVigente> abiertosDe(
            DSLContext dsl, UUID grupoId, UUID usuarioId, UUID participanteId, boolean esLaUnica, Moneda moneda) {
        return dsl.fetch(
                        """
                        SELECT t.id, replace(t.clave_idempotencia, 'aporte-cobrado:', '')::uuid AS pago_id,
                               GREATEST(nucleo_financiero.fn_bil_vigente(t.id) - nucleo_financiero.fn_bil_restituido(t.id), 0) AS queda,
                               nucleo_financiero.fn_bil_restituido(t.id) > 0 AS con_restitucion
                          FROM nucleo_financiero.transaccion_billetera t
                         WHERE t.grupo_id = ? AND t.tipo = 'APORTE_A_GRUPO' AND t.estado = 'APLICADA'
                           AND t.iniciada_por = ? AND t.moneda = ?
                           AND (t.participante_id = ? OR (t.participante_id IS NULL AND ?))
                           AND NOT EXISTS (SELECT 1 FROM nucleo_financiero.devolucion_de_movimiento d
                                            WHERE d.transaccion_original_id = t.id AND d.via = 'CIERRE')
                         ORDER BY t.registrada_en, t.id
                        """,
                        grupoId,
                        usuarioId,
                        moneda.name(),
                        participanteId,
                        esLaUnica)
                .map(f -> new AporteVigente(
                        f.get("id", UUID.class),
                        f.get("pago_id", UUID.class),
                        Dinero.de(f.get("queda", BigDecimal.class), moneda),
                        f.get("con_restitucion", Boolean.class)));
    }

    /** Cierra el aporte: {@code monto} es lo que le toca en el reparto, que puede ser cero. */
    public void cerrar(DSLContext dsl, UUID aporteId, Dinero monto, UUID solicitudDeRetiro) {
        dsl.execute(
                """
                INSERT INTO nucleo_financiero.devolucion_de_movimiento (transaccion_original_id, via, monto, moneda, solicitud_retiro_id)
                VALUES (?, 'CIERRE', ?, ?, ?)
                """,
                aporteId,
                monto.monto(),
                monto.moneda().name(),
                solicitudDeRetiro);
    }

    /** Si por ese retiro ya se cerro algun aporte: su deuda ya se desconto, y lo que llegue despues vuelve entero. */
    public boolean yaLiquidado(DSLContext dsl, UUID solicitudDeRetiro) {
        return dsl.fetchOne(
                        "SELECT EXISTS (SELECT 1 FROM nucleo_financiero.devolucion_de_movimiento WHERE solicitud_retiro_id = ? AND via = 'CIERRE')",
                        solicitudDeRetiro)
                .get(0, Boolean.class);
    }

    /** Las vias que devuelven con una transaccion propia. */
    public enum Via {
        REEMBOLSO,
        REVERSO
    }

    /** Anota que {@code transaccionId} devuelve {@code monto} de {@code originalId}. En la misma transaccion que la mueve. */
    public void anotar(DSLContext dsl, UUID originalId, Via via, Dinero monto, UUID transaccionId) {
        dsl.execute(
                """
                INSERT INTO nucleo_financiero.devolucion_de_movimiento (transaccion_original_id, via, monto, moneda, transaccion_id)
                VALUES (?, ?, ?, ?, ?)
                """,
                originalId,
                via.name(),
                monto.monto(),
                monto.moneda().name(),
                transaccionId);
    }

    /** Si ese movimiento ya se devolvio al terminar su grupo, o es el pago de un reparto. */
    public boolean yaSeCerro(DSLContext dsl, UUID transaccionId) {
        return Datos.comoSistema(
                dsl, () -> dsl.fetchOne("SELECT nucleo_financiero.fn_bil_devuelto_al_cierre(?)", transaccionId)
                        .get(0, Boolean.class));
    }

    /** Si un reverso sin saldo dejo ese movimiento como restitucion pendiente o cerrada. */
    public boolean dejoRestitucion(DSLContext dsl, UUID transaccionId) {
        return Datos.comoSistema(
                dsl, () -> dsl.fetchOne("SELECT nucleo_financiero.fn_bil_restituido(?) > 0", transaccionId)
                        .get(0, Boolean.class));
    }

    /** Cuanto de ese movimiento se puede devolver todavia, descontado lo que ya volvio por cualquier via. */
    public BigDecimal devolvible(DSLContext dsl, UUID transaccionId) {
        return Datos.comoSistema(dsl, () -> dsl.fetchOne("SELECT nucleo_financiero.fn_bil_devolvible(?)", transaccionId)
                .get(0, BigDecimal.class));
    }

    public boolean tieneClaveQueEmpieza(DSLContext dsl, UUID transaccionId, String prefijo) {
        return dsl.fetchOne(
                        "SELECT EXISTS (SELECT 1 FROM nucleo_financiero.transaccion_billetera WHERE id = ? AND starts_with(clave_idempotencia, ?))",
                        transaccionId,
                        prefijo)
                .get(0, Boolean.class);
    }
}
