package bo.aportaya.tarifas.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-33 · una devolucion, dicha a {@code cumplimiento} para que compruebe que es la del reclamo que va a cerrar (R-CON-10).
 * Solo la abre su identidad de servicio, por eso corre como sistema. No decide si corresponde: eso es de cumplimiento.
 */
@Service
public class DevolucionParaElReclamo {

    /** SQL-SEGURO: literal de texto, sin entrada interpolada. */
    private static final String CONSULTA =
            """
            SELECT d.reclamo_id, d.monto_devuelto, d.estado, v.moneda, v.usuario_obligado_id
              FROM tarifas.devolucion_comision d
              JOIN tarifas.devengo_comision v ON v.id = d.devengo_id
             WHERE d.id = ?::uuid""";

    private final DSLContext dsl;

    public DevolucionParaElReclamo(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Transactional(readOnly = true)
    public Hallada ver(UUID devolucionId) {
        return Datos.comoSistema(dsl, () -> dsl.fetchOptional(CONSULTA, devolucionId)
                .map(r -> new Hallada(
                        devolucionId,
                        r.get("reclamo_id", UUID.class),
                        r.get("usuario_obligado_id", UUID.class),
                        Dinero.de(
                                r.get("monto_devuelto", BigDecimal.class),
                                Moneda.valueOf(r.get("moneda", String.class).trim())),
                        r.get("estado", String.class)))
                .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(33, 5), "Esa devolucion no existe.")));
    }

    /** {@code reclamoId} nulo: la devolucion no nacio de un reclamo. {@code usuarioId}: quien pago la comision. */
    public record Hallada(UUID devolucionId, UUID reclamoId, UUID usuarioId, Dinero monto, String estado) {}
}
