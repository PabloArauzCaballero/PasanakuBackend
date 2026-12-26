package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.plataforma.datos.Datos;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

/** El nivel de debida diligencia de la billetera de una persona, y lo que arrastra al cambiar. Lo decide {@code cumplimiento}. */
@Repository
public class NivelDeDiligenciaRepositorio {

    public record Cambio(UUID cuentaId, String anterior) {}

    public boolean tieneBilletera(DSLContext dsl, UUID usuarioId) {
        return Datos.comoSistema(dsl, () -> !dsl.fetch(
                        "SELECT 1 FROM nucleo_financiero.cuenta_billetera WHERE usuario_id = ? AND tipo = 'USUARIO'",
                        usuarioId)
                .isEmpty());
    }

    /**
     * Cambia el nivel de sus billeteras si esa decision es posterior a la ultima aplicada: la precondicion va en la escritura. El
     * bloqueo de la fila es el mismo que toma una operacion, asi que ninguna queda a mitad entre un tope y el otro.
     */
    public List<Cambio> cambiar(DSLContext dsl, UUID usuarioId, String nivel, OffsetDateTime decididoEn) {
        return Datos.comoSistema(dsl, () -> dsl.fetch(
                        """
                        WITH antes AS (
                            SELECT id, nivel_debida_diligencia
                              FROM nucleo_financiero.cuenta_billetera
                             WHERE usuario_id = ? AND tipo = 'USUARIO' AND estado <> 'CERRADA'
                             ORDER BY id
                               FOR UPDATE)
                        UPDATE nucleo_financiero.cuenta_billetera c
                           SET nivel_debida_diligencia = ?, nivel_desde = ?::timestamptz
                          FROM antes
                         WHERE c.id = antes.id AND (c.nivel_desde IS NULL OR c.nivel_desde < ?::timestamptz)
                        RETURNING c.id, antes.nivel_debida_diligencia AS anterior
                        """,
                        usuarioId,
                        nivel,
                        decididoEn,
                        decididoEn)
                .map(f -> new Cambio(f.get("id", UUID.class), f.get("anterior", String.class))));
    }

    /**
     * Lo consumido se cuenta por limite, y cada nivel tiene los suyos: sin esto, cambiar de nivel pondria el contador en cero y en
     * un mismo mes se sumarian los dos topes. Pasa las ventanas abiertas al limite equivalente (mismo concepto, ventana y
     * moneda). El del nivel que se deja es el total hasta ahora, asi que reemplaza lo que hubiera de una vez anterior.
     */
    public int pasarLoConsumido(DSLContext dsl, UUID cuentaId, String anterior, String nuevo, OffsetDateTime ahora) {
        return Datos.comoSistema(
                dsl,
                () -> dsl.execute(
                        """
                        INSERT INTO nucleo_financiero.consumo_limite AS actual
                            (id, cuenta_billetera_id, limite_id, ventana_inicio, ventana_fin, monto_acumulado,
                             cantidad_acumulada, actualizado_en)
                        SELECT gen_random_uuid(), c.cuenta_billetera_id, n.id, c.ventana_inicio, c.ventana_fin,
                               SUM(c.monto_acumulado), SUM(c.cantidad_acumulada), ?::timestamptz
                          FROM nucleo_financiero.consumo_limite c
                          JOIN catalogo.limite_operativo_billetera v
                            ON v.id = c.limite_id AND v.nivel_debida_diligencia = ? AND v.ventana <> 'OPERACION'
                          JOIN catalogo.limite_operativo_billetera n
                            ON n.concepto = v.concepto AND n.ventana = v.ventana AND n.moneda = v.moneda
                           AND n.nivel_debida_diligencia = ? AND n.activo
                           AND n.vigente_desde <= ?::date AND (n.vigente_hasta IS NULL OR n.vigente_hasta >= ?::date)
                         WHERE c.cuenta_billetera_id = ? AND c.ventana_fin > ?::timestamptz
                         GROUP BY c.cuenta_billetera_id, n.id, c.ventana_inicio, c.ventana_fin
                        ON CONFLICT (cuenta_billetera_id, limite_id, ventana_inicio) DO UPDATE
                           SET monto_acumulado = EXCLUDED.monto_acumulado,
                               cantidad_acumulada = EXCLUDED.cantidad_acumulada,
                               actualizado_en = EXCLUDED.actualizado_en
                        """,
                        ahora,
                        anterior,
                        nuevo,
                        ahora.toLocalDate(),
                        ahora.toLocalDate(),
                        cuentaId,
                        ahora));
    }

    /** Rastro append-only del cambio (regla 90.2.7): de que nivel a cual, sin importes ni datos de la persona. Reservado (R-AUD-18). */
    public void anotar(
            DSLContext dsl, UUID cuentaId, String anterior, String nuevo, UUID correlacion, OffsetDateTime ahora) {
        dsl.execute(
                """
                INSERT INTO comun.bitacora_evento
                    (id, entidad, entidad_id, accion, actor_rol, origen, correlation_id, valor_anterior, valor_nuevo,
                     campos_modificados, motivo, reservada, fecha_hora)
                VALUES (gen_random_uuid(), 'cuenta_billetera', ?, 'CAMBIO_ESTADO', 'SISTEMA', 'TAREA_PROGRAMADA', ?,
                        jsonb_build_object('nivel_debida_diligencia', ?::text),
                        jsonb_build_object('nivel_debida_diligencia', ?::text),
                        'nivel_debida_diligencia', 'Cumplimiento elevo la debida diligencia', true, ?::timestamptz)
                """,
                cuentaId,
                correlacion,
                anterior,
                nuevo,
                ahora);
    }
}
