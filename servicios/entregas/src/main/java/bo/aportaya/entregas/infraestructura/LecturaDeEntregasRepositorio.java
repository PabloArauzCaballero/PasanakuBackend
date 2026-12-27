package bo.aportaya.entregas.infraestructura;

import bo.aportaya.entregas.dominio.LecturaDeEntrega.Deduccion;
import bo.aportaya.entregas.dominio.LecturaDeEntrega.Detalle;
import bo.aportaya.entregas.dominio.LecturaDeEntrega.Fila;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/**
 * Lecturas de la entrega para el backoffice (EJEC10, R3 del ejecutor de ejec4 / R4-03 de la revision): solo lectura,
 * solo el esquema propio, consultas parametrizadas. El orden de la bandeja es determinista: {@code (fecha_programada,
 * id)}, con el id como desempate, y el cursor por esa misma tupla (sin OFFSET).
 */
@Component
public class LecturaDeEntregasRepositorio {

    public Optional<Detalle> detalle(DSLContext dsl, UUID entregaId) {
        return dsl.fetchOptional(
                        """
                        SELECT e.id, e.estado, e.grupo_id, e.periodo_id, e.turno_id, e.cupo_id,
                               e.beneficiario_participante_id, e.fecha_programada, e.metodo_desembolso,
                               e.monto_bolsa_bruto, e.total_deducciones, e.monto_neto_a_entregar, e.moneda,
                               e.autorizada_por, e.fecha_autorizacion, e.ejecutada_por,
                               f.estado AS f_estado, f.monto_pozo, f.monto_confirmado, f.monto_cubierto_mutual,
                               f.monto_pendiente, f.fondeada_por, f.fondeada_en,
                               o.id AS o_id, o.estado AS o_estado, o.monto AS o_monto, o.creada_en AS o_creada_en,
                               entregas.fn_ent_usuario_beneficiario(e.id) AS afectado
                          FROM entregas.entrega_fondo e
                          LEFT JOIN entregas.fondeo_entrega f ON f.entrega_id = e.id
                          LEFT JOIN entregas.orden_desembolso o
                                 ON o.entrega_id = e.id AND o.estado NOT IN ('RECHAZADA', 'FALLIDA', 'REVERSADA', 'CANCELADA', 'DEVUELTA_POR_BANCO')
                         WHERE e.id = ?""",
                        entregaId)
                .map(LecturaDeEntregasRepositorio::aDetalle);
    }

    public List<Deduccion> deducciones(DSLContext dsl, UUID entregaId) {
        return dsl.fetch(
                        """
                        SELECT tipo, descripcion, monto, es_obligatoria, referencia_origen_id
                          FROM entregas.deduccion_entrega
                         WHERE entrega_id = ? AND revertida_en IS NULL
                         ORDER BY aplicada_en, id""",
                        entregaId)
                .map(r -> new Deduccion(
                        r.get("tipo", String.class),
                        r.get("descripcion", String.class),
                        r.get("monto", BigDecimal.class),
                        Boolean.TRUE.equals(r.get("es_obligatoria", Boolean.class)),
                        r.get("referencia_origen_id", UUID.class)));
    }

    /**
     * @param estados lista blanca ya validada por quien llama; vacia = todas
     * @param soloSinOrdenViva la bandeja POR_EMITIR: AUTORIZADA y sin orden viva
     */
    public List<Fila> listar(
            DSLContext dsl,
            List<String> estados,
            boolean soloSinOrdenViva,
            Optional<LocalDate> despuesDeFecha,
            Optional<UUID> despuesDeId,
            int limite) {
        // Una sola consulta fija y parametrizada (sin SQL armado a mano, regla 90.1.12): cada filtro se apaga con su
        // parametro. La orden viva es la que cuenta uq_orden_desembolso_viva_de_entrega.
        String[] filtro = estados.toArray(String[]::new);
        LocalDate fecha = despuesDeFecha.orElse(null);
        UUID id = despuesDeId.orElse(null);
        return dsl.fetch(
                        """
                        SELECT e.id, e.estado, e.grupo_id, e.periodo_id, e.turno_id, e.beneficiario_participante_id,
                               e.monto_bolsa_bruto, e.monto_neto_a_entregar, e.moneda, e.fecha_programada,
                               e.autorizada_por, entregas.fn_ent_usuario_beneficiario(e.id) AS afectado,
                               EXISTS (SELECT 1 FROM entregas.orden_desembolso o
                                        WHERE o.entrega_id = e.id
                                          AND o.estado NOT IN ('RECHAZADA', 'FALLIDA', 'REVERSADA', 'CANCELADA', 'DEVUELTA_POR_BANCO')) AS con_orden
                          FROM entregas.entrega_fondo e
                         WHERE (cardinality(CAST(? AS varchar[])) = 0 OR e.estado = ANY (CAST(? AS varchar[])))
                           AND (NOT CAST(? AS boolean)
                                OR NOT EXISTS (SELECT 1 FROM entregas.orden_desembolso o
                                                WHERE o.entrega_id = e.id
                                                  AND o.estado NOT IN ('RECHAZADA', 'FALLIDA', 'REVERSADA', 'CANCELADA', 'DEVUELTA_POR_BANCO')))
                           AND (CAST(? AS date) IS NULL
                                OR (e.fecha_programada, e.id) > (CAST(? AS date), CAST(? AS uuid)))
                           AND entregas.fn_ent_usuario_beneficiario(e.id) IS NOT NULL
                         ORDER BY e.fecha_programada, e.id
                         LIMIT ?""",
                        filtro,
                        filtro,
                        soloSinOrdenViva,
                        fecha,
                        fecha,
                        id,
                        limite)
                .map(r -> new Fila(
                        r.get("id", UUID.class),
                        r.get("estado", String.class),
                        r.get("grupo_id", UUID.class),
                        r.get("periodo_id", UUID.class),
                        r.get("turno_id", UUID.class),
                        r.get("beneficiario_participante_id", UUID.class),
                        r.get("monto_bolsa_bruto", BigDecimal.class),
                        r.get("monto_neto_a_entregar", BigDecimal.class),
                        r.get("moneda", String.class),
                        r.get("fecha_programada", LocalDate.class),
                        r.get("autorizada_por", UUID.class),
                        Boolean.TRUE.equals(r.get("con_orden", Boolean.class)),
                        r.get("afectado", UUID.class)));
    }

    /**
     * R10-06 · cuantas entregas del mismo filtro NO se muestran porque no se puede registrar a quien afectan (sin titular
     * confirmado). Se dice cuantas, no cuales.
     */
    public int omitidasSinTitular(DSLContext dsl, List<String> estados, boolean soloSinOrdenViva) {
        String[] filtro = estados.toArray(String[]::new);
        return dsl.fetchOne(
                        """
                        SELECT count(*)::int
                          FROM entregas.entrega_fondo e
                         WHERE (cardinality(CAST(? AS varchar[])) = 0 OR e.estado = ANY (CAST(? AS varchar[])))
                           AND (NOT CAST(? AS boolean)
                                OR NOT EXISTS (SELECT 1 FROM entregas.orden_desembolso o
                                                WHERE o.entrega_id = e.id
                                                  AND o.estado NOT IN ('RECHAZADA', 'FALLIDA', 'REVERSADA', 'CANCELADA', 'DEVUELTA_POR_BANCO')))
                           AND entregas.fn_ent_usuario_beneficiario(e.id) IS NULL""",
                        filtro,
                        filtro,
                        soloSinOrdenViva,
                        soloSinOrdenViva)
                .get(0, Integer.class);
    }

    /** R10-06 (regla 90.2.7) · quien leyo datos de cobro de quien, cuantas filas, cuando y desde donde. */
    public void registrarLectura(
            DSLContext dsl,
            UUID consultor,
            UUID afectado,
            String justificacion,
            int filas,
            String ip,
            OffsetDateTime ahora) {
        dsl.execute(
                """
                INSERT INTO comun.registro_acceso_datos
                    (usuario_consultor_id, usuario_afectado_id, tipo_dato, operacion, justificacion, cantidad_registros,
                     ip_origen, fecha_hora)
                VALUES (?, ?, 'HISTORIAL_PAGOS', 'LECTURA', ?, ?, CAST(? AS inet), CAST(? AS timestamptz))""",
                consultor,
                afectado,
                justificacion,
                filas,
                ip,
                ahora);
    }

    private static Detalle aDetalle(Record r) {
        return new Detalle(
                r.get("id", UUID.class),
                r.get("estado", String.class),
                r.get("grupo_id", UUID.class),
                r.get("periodo_id", UUID.class),
                r.get("turno_id", UUID.class),
                r.get("cupo_id", UUID.class),
                r.get("beneficiario_participante_id", UUID.class),
                r.get("fecha_programada", LocalDate.class),
                r.get("metodo_desembolso", String.class),
                r.get("monto_bolsa_bruto", BigDecimal.class),
                r.get("total_deducciones", BigDecimal.class),
                r.get("monto_neto_a_entregar", BigDecimal.class),
                r.get("moneda", String.class),
                r.get("autorizada_por", UUID.class),
                r.get("fecha_autorizacion", OffsetDateTime.class),
                r.get("ejecutada_por", UUID.class),
                r.get("f_estado", String.class),
                r.get("monto_pozo", BigDecimal.class),
                r.get("monto_confirmado", BigDecimal.class),
                r.get("monto_cubierto_mutual", BigDecimal.class),
                r.get("monto_pendiente", BigDecimal.class),
                r.get("fondeada_por", UUID.class),
                r.get("fondeada_en", OffsetDateTime.class),
                r.get("o_id", UUID.class),
                r.get("o_estado", String.class),
                r.get("o_monto", BigDecimal.class),
                r.get("o_creada_en", OffsetDateTime.class),
                r.get("afectado", UUID.class));
    }

    /**
     * Lo recibido por participante en un grupo (dec8, decision de Pablo 2026-12-10, D23): la entrega NETA
     * ({@code monto_neto_a_entregar}, ya sin deducciones) de las entregas ENTREGADAS o CONFIRMADAS. Nunca la bolsa bruta
     * ni una entrega que no llego a manos del beneficiario. Ordenado por moneda y participante: salida determinista.
     */
    public List<bo.aportaya.entregas.aplicacion.ConsultarRecibidoDelGrupo.DeUnParticipante> recibidoPorParticipante(
            DSLContext dsl, UUID grupoId) {
        return dsl.fetch(
                        """
                        SELECT e.beneficiario_participante_id, e.moneda, sum(e.monto_neto_a_entregar) AS recibido
                          FROM entregas.entrega_fondo e
                         WHERE e.grupo_id = ?
                           AND e.estado IN ('ENTREGADA', 'CONFIRMADA')
                         GROUP BY e.beneficiario_participante_id, e.moneda
                         ORDER BY e.moneda, e.beneficiario_participante_id""",
                        grupoId)
                .map(f -> new bo.aportaya.entregas.aplicacion.ConsultarRecibidoDelGrupo.DeUnParticipante(
                        f.get("moneda", String.class).trim(),
                        f.get("beneficiario_participante_id", UUID.class),
                        f.get("recibido", BigDecimal.class)));
    }
}
