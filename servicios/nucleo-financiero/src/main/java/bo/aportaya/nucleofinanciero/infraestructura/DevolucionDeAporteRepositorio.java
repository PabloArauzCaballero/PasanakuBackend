package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** R-BIL-51 · por donde volvio cada aporte. La unicidad la impone la base; aca se pregunta para rechazar con un motivo. */
@Component
public class DevolucionDeAporteRepositorio {

    /** Un aporte de una persona a un grupo y lo que queda de el despues de sus reembolsos y reversos. */
    public record AporteVigente(UUID aporteId, UUID pagoId, Dinero queda) {}

    /** Los aportes de esa persona al grupo que todavia no se cerraron. Se llama con la billetera del grupo tomada. */
    public List<AporteVigente> abiertosDe(DSLContext dsl, UUID grupoId, UUID usuarioId, Moneda moneda) {
        return dsl.fetch(
                        """
                        SELECT t.id, replace(t.clave_idempotencia, 'aporte-cobrado:', '')::uuid AS pago_id,
                               nucleo_financiero.fn_bil_aporte_vigente(t.id) AS queda
                          FROM nucleo_financiero.transaccion_billetera t
                         WHERE t.grupo_id = ? AND t.tipo = 'APORTE_A_GRUPO' AND t.estado = 'APLICADA'
                           AND t.iniciada_por = ? AND t.moneda = ?
                           AND NOT EXISTS (SELECT 1 FROM nucleo_financiero.devolucion_de_aporte d
                                            WHERE d.aporte_id = t.id AND d.via = 'CIERRE')
                         ORDER BY t.registrada_en, t.id
                        """,
                        grupoId,
                        usuarioId,
                        moneda.name())
                .map(f -> new AporteVigente(
                        f.get("id", UUID.class),
                        f.get("pago_id", UUID.class),
                        Dinero.de(f.get("queda", BigDecimal.class), moneda)));
    }

    public boolean yaSeCerroEl(DSLContext dsl, UUID solicitudDeRetiro) {
        return dsl.fetchOne(
                        "SELECT EXISTS (SELECT 1 FROM nucleo_financiero.devolucion_de_aporte WHERE solicitud_retiro_id = ?)",
                        solicitudDeRetiro)
                .get(0, Boolean.class);
    }

    /** Cierra el aporte: {@code monto} es lo que le toca en el reparto, que puede ser cero. */
    public void cerrar(DSLContext dsl, UUID aporteId, Dinero monto, UUID solicitudDeRetiro) {
        dsl.execute(
                """
                INSERT INTO nucleo_financiero.devolucion_de_aporte (aporte_id, via, monto, moneda, solicitud_retiro_id)
                VALUES (?, 'CIERRE', ?, ?, ?)
                """,
                aporteId,
                monto.monto(),
                monto.moneda().name(),
                solicitudDeRetiro);
    }

    public void reembolsado(DSLContext dsl, UUID aporteId, Dinero monto, UUID transaccionId) {
        dsl.execute(
                """
                INSERT INTO nucleo_financiero.devolucion_de_aporte (aporte_id, via, monto, moneda, transaccion_id)
                VALUES (?, 'REEMBOLSO', ?, ?, ?)
                """,
                aporteId,
                monto.monto(),
                monto.moneda().name(),
                transaccionId);
    }

    /** Si esa transaccion es de un aporte que ya se devolvio al terminar su grupo, o es el pago de un reparto. */
    public boolean yaSeCerro(DSLContext dsl, UUID transaccionId) {
        return Datos.comoSistema(
                dsl, () -> dsl.fetchOne("SELECT nucleo_financiero.fn_bil_es_de_un_aporte_cerrado(?)", transaccionId)
                        .get(0, Boolean.class));
    }

    public BigDecimal vigente(DSLContext dsl, UUID aporteId) {
        return dsl.fetchOne("SELECT nucleo_financiero.fn_bil_aporte_vigente(?)", aporteId)
                .get(0, BigDecimal.class);
    }
}
