package bo.aportaya.aportes.infraestructura;

import bo.aportaya.plataforma.dominio.Dinero;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * P-22 · lo que {@code aportes} necesita para seguir a una reversa CU-14 de la billetera: ubicar el pago que la
 * transaccion reversada habia aplicado y pasarlo a {@code REVERSADO}.
 *
 * <p>Separado de {@link PagoRepositorio} porque el evento de {@code nucleo-financiero} no trae el {@code pagoId}: trae la
 * obligacion, el importe y la moneda (pacto {@code nucleo-financiero-aportes-transaccion-reversada.json}).
 */
@Component
public class ReversaDePagoRepositorio {

    /**
     * R8-27 · marca durable (append-only, en {@code aportes.evento_consumido} con {@code id_evento = pagoId}) de un pago cuya
     * transaccion de billetera {@code nucleo} ya reverso pero que aca quedo NO_REVERTIBLE: la plata ya volvio, asi que ningun
     * reembolso de ese pago se puede ejecutar ({@code AprobacionDeReembolsoRepositorio.aprobar} la exige ausente en su escritura).
     */
    public static final String MARCA_PAGO_NO_APLICADO = "aportes.transacciones-reversadas.pago-no-aplicado";

    /** R8-27 · si el pago tiene la marca de reversa no aplicada; solo para elegir el mensaje del rechazo. */
    public static boolean conReversaNoAplicada(DSLContext dsl, UUID pagoId) {
        return dsl.fetchExists(dsl.selectOne()
                .from(DSL.table(DSL.name("aportes", "evento_consumido")))
                .where(DSL.field("id_evento", UUID.class).eq(pagoId))
                .and(DSL.field("consumidor", String.class).eq(MARCA_PAGO_NO_APLICADO)));
    }

    /**
     * El pago VIGENTE ({@code ACREDITADO}) de la obligacion con exactamente ese importe y esa moneda. Si hay varios
     * iguales, el mas reciente (orden determinista): el estado y el saldo de la cuota quedan iguales con cualquiera; la
     * eleccion es la ambiguedad A9-1 del PLAN de EJEC8 (H9). Con {@code cual} no hay eleccion: es ese o ninguno.
     */
    public Optional<UUID> vigenteDeImporte(DSLContext dsl, UUID obligacionId, Dinero monto, Optional<UUID> cual) {
        // SQL-SEGURO: literal de texto, `?` con bind real, sin entrada interpolada.
        return dsl.fetchOptional(
                        """
                        SELECT pago.id FROM aportes.pago
                         WHERE pago.obligacion_id = ?
                           AND pago.monto = ?
                           AND pago.moneda = ?
                           AND pago.id = COALESCE(?::uuid, pago.id)
                           AND COALESCE((SELECT h.estado_nuevo FROM aportes.historial_estado_pago h
                                          WHERE h.pago_id = pago.id ORDER BY h.fecha_hora DESC, h.id DESC LIMIT 1),
                                        pago.estado) = 'ACREDITADO'
                         ORDER BY COALESCE(pago.fecha_hora_acreditacion, pago.fecha_hora_pago) DESC, pago.id DESC
                         LIMIT 1
                        """,
                        obligacionId,
                        monto.monto(),
                        monto.moneda().name(),
                        cual.orElse(null))
                .map(f -> f.get(0, UUID.class));
    }

    /** Con que se pago: solo lo pagado con saldo vuelve al saldo cuando se reversa. */
    public String canalDe(DSLContext dsl, UUID pagoId) {
        return dsl.select(DSL.field("canal", String.class))
                .from(DSL.table(DSL.name("aportes", "pago")))
                .where(DSL.field("id", UUID.class).eq(pagoId))
                .fetchSingle(0, String.class);
    }

    /** Si ese pago tiene un reembolso hecho que sigue en pie. Uno pedido, o aprobado y sin devolver, no cuenta: no devolvio nada. */
    public boolean conReembolsoAprobado(DSLContext dsl, UUID pagoId) {
        // SQL-SEGURO: literal de texto, `?` con bind real, sin entrada interpolada.
        return dsl.fetchOne(
                        """
                        SELECT EXISTS (SELECT 1 FROM aportes.reembolso r
                                        WHERE r.pago_id = ?
                                          AND COALESCE((SELECT h.estado_nuevo FROM aportes.historial_estado_reembolso h
                                                         WHERE h.reembolso_id = r.id
                                                         ORDER BY h.fecha_hora DESC, h.id DESC LIMIT 1),
                                                       r.estado) NOT IN ('SOLICITADO', 'APROBADO', 'RECHAZADO'))
                        """,
                        pagoId)
                .get(0, Boolean.class);
    }

    /**
     * {@code ACREDITADO} pasa a {@code REVERSADO} con una fila de historial (R-BIL-30, append-only). La precondicion va en
     * la escritura y {@code uq_historial_estado_pago_salida} decide la carrera: {@code false} si el pago ya no estaba
     * {@code ACREDITADO}.
     */
    public boolean reversar(DSLContext dsl, UUID pagoId, UUID transaccionOriginalId) {
        return dsl.execute(
                        """
                        INSERT INTO aportes.historial_estado_pago
                            (id, pago_id, estado_anterior, estado_nuevo, motivo, fecha_hora)
                        SELECT gen_random_uuid(), pago.id, 'ACREDITADO', 'REVERSADO',
                               'Reversa CU-14 de la transaccion de billetera ' || ?, clock_timestamp()
                          FROM aportes.pago
                         WHERE pago.id = ?
                           AND COALESCE((SELECT h.estado_nuevo FROM aportes.historial_estado_pago h
                                          WHERE h.pago_id = pago.id ORDER BY h.fecha_hora DESC, h.id DESC LIMIT 1),
                                        pago.estado) = 'ACREDITADO'
                        ON CONFLICT (pago_id, estado_anterior) DO NOTHING
                        """,
                        transaccionOriginalId.toString(),
                        pagoId)
                == 1;
    }

    /**
     * La cuota baja lo reversado con la precondicion EN la escritura (regla 96.3.2): solo si sigue en la {@code version}
     * leida bajo candado, en la misma moneda, y lo pagado alcanza para restar el importe. {@code false} si no afecto
     * exactamente una fila: quien llama aborta la transaccion entera.
     */
    public boolean revertirPagoSiSigue(
            DSLContext dsl, UUID obligacionId, Dinero monto, String nuevoEstado, int versionEsperada) {
        return dsl.update(DSL.table(DSL.name("aportes", "obligacion_aporte")))
                        .set(
                                DSL.field("monto_pagado", BigDecimal.class),
                                DSL.field("monto_pagado", BigDecimal.class).minus(monto.monto()))
                        .set(DSL.field("estado", String.class), nuevoEstado)
                        .set(DSL.field("version", Integer.class), versionEsperada + 1)
                        .where(DSL.field("id", UUID.class).eq(obligacionId))
                        .and(DSL.field("version", Integer.class).eq(versionEsperada))
                        .and(DSL.field("moneda", String.class).eq(monto.moneda().name()))
                        .and(DSL.field("monto_pagado", BigDecimal.class).ge(monto.monto()))
                        .execute()
                == 1;
    }

    /**
     * R8-24 · si la marca por original ya existe, de LECTURA: quien llama la consulta bajo el candado de la obligacion y la
     * escribe (con {@code Consumidos.registrar}, que decide por clave unica) solo si la reversa se aplica.
     */
    public boolean originalYaAplicada(DSLContext dsl, UUID marca, String consumidor) {
        // SQL-SEGURO: literal de texto, `?` con bind real, sin entrada interpolada.
        return dsl.fetchExists(dsl.selectOne()
                .from(DSL.table(DSL.name("aportes", "evento_consumido")))
                .where(DSL.field("id_evento", UUID.class).eq(marca))
                .and(DSL.field("consumidor", String.class).eq(consumidor)));
    }
}
