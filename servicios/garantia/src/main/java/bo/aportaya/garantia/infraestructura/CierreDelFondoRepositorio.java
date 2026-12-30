package bo.aportaya.garantia.infraestructura;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** Lo que el cierre del fondo necesita leer, siempre filtrado por el grupo: el fondo de uno no cubre a otro. */
@Component
public class CierreDelFondoRepositorio {

    /** El capital que cada participante del grupo todavia le debe al fondo. */
    public Map<UUID, Dinero> deudaPorParticipante(DSLContext dsl, UUID grupoId, Moneda moneda) {
        var salida = new LinkedHashMap<UUID, Dinero>();
        dsl.fetch(
                        """
                        SELECT participante_id,
                               SUM(LEAST(saldo_actual, GREATEST(capital_original - total_abonado, 0))) AS debe
                          FROM garantia.deuda_participante
                         WHERE grupo_id = ? AND moneda = ? AND acreedor = 'FONDO_GARANTIA' AND saldo_actual > 0
                           AND estado IN ('VIGENTE', 'EN_MORA', 'EN_PLAN_DE_PAGO', 'JUDICIALIZADA')
                         GROUP BY participante_id
                         ORDER BY participante_id
                        """,
                        grupoId,
                        moneda.name())
                .forEach(f -> salida.put(
                        f.get("participante_id", UUID.class), Dinero.de(f.get("debe", BigDecimal.class), moneda)));
        return salida;
    }

    /** Ya hubo devolucion de este fondo, por el camino que sea (CU-29 no lo marca como cerrado). */
    public boolean yaSeDevolvio(DSLContext dsl, UUID fondoId) {
        return dsl.fetchOne("SELECT 1 FROM garantia.devolucion_fondo WHERE fondo_id = ? LIMIT 1", fondoId) != null;
    }
}
