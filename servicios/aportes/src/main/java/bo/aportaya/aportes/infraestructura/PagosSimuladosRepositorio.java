package bo.aportaya.aportes.infraestructura;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.Record;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * EJEC-18 · lectura de los pagos y del estado del aviso de su orden, para los botones de la pasarela SIMULADA. Solo
 * lee: nada se escribe aca (el aviso lo escribe CU-100). Devuelve ids, periodo, monto con su moneda y la referencia
 * tecnica de la orden; ningun dato de la persona (regla 90.2). Cual de estos pagos tiene orden en el doble lo decide el
 * caso de uso preguntandole a la pasarela, no un prefijo copiado aca.
 */
@Component
public class PagosSimuladosRepositorio {

    /** Filas de una lectura: el mismo {@code maxItems} del contrato (no es cifra regulatoria; patron de {@code ConsultarGruposDeBackoffice.FILAS}). */
    public static final int FILAS = 500;

    /**
     * El estado del aviso del pago: PROCESADO si alguno lo concilio; si no, el ultimo recibido (DESCARTADO); sin
     * ninguno, null.
     */
    static final Field<String> ESTADO_AVISO = DSL.field(
            "(SELECT " + WebhookRepositorio.ESTADO_VIGENTE + " FROM aportes.webhook_pasarela w WHERE "
                    + WebhookRepositorio.PAGO_VIGENTE + " = p.id ORDER BY (" + WebhookRepositorio.ESTADO_VIGENTE
                    + " = 'PROCESADO') DESC, w.recibido_en DESC, w.id DESC LIMIT 1)",
            String.class);

    public Optional<PagoConOrden> uno(DSLContext dsl, UUID pagoId) {
        return leer(dsl, DSL.field("p.id", UUID.class).eq(pagoId), 1).stream().findFirst();
    }

    /** Los pagos del grupo (y periodo, si viene) con referencia de proveedor, ordenados por (periodo, pago). */
    public List<PagoConOrden> delGrupo(DSLContext dsl, UUID grupoId, Optional<UUID> periodoId) {
        Condition condicion = DSL.field("o.grupo_id", UUID.class).eq(grupoId);
        if (periodoId.isPresent()) {
            condicion = condicion.and(DSL.field("o.periodo_id", UUID.class).eq(periodoId.get()));
        }
        return leer(dsl, condicion, FILAS);
    }

    private List<PagoConOrden> leer(DSLContext dsl, Condition condicion, int limite) {
        return dsl.select(
                        DSL.field("p.id", UUID.class).as("id"),
                        DSL.field("p.obligacion_id", UUID.class).as("obligacion_id"),
                        DSL.field("o.grupo_id", UUID.class).as("grupo_id"),
                        DSL.field("o.periodo_id", UUID.class).as("periodo_id"),
                        DSL.field("p.monto", BigDecimal.class).as("monto"),
                        DSL.field("p.moneda", String.class).as("moneda"),
                        DSL.field("p.referencia_proveedor", String.class).as("referencia"),
                        ESTADO_AVISO.as("aviso"))
                .from(DSL.table(DSL.name("aportes", "pago")).as("p"))
                .join(DSL.table(DSL.name("aportes", "obligacion_aporte")).as("o"))
                .on(DSL.field("o.id", UUID.class).eq(DSL.field("p.obligacion_id", UUID.class)))
                .where(condicion)
                .and(DSL.field("p.referencia_proveedor", String.class).isNotNull())
                .orderBy(DSL.field("o.periodo_id"), DSL.field("p.id"))
                .limit(limite)
                .fetch(PagosSimuladosRepositorio::mapear);
    }

    private static PagoConOrden mapear(Record f) {
        String aviso = f.get("aviso", String.class);
        return new PagoConOrden(
                f.get("id", UUID.class),
                f.get("obligacion_id", UUID.class),
                f.get("grupo_id", UUID.class),
                f.get("periodo_id", UUID.class),
                Dinero.de(f.get("monto", BigDecimal.class), Moneda.valueOf(f.get("moneda", String.class))),
                f.get("referencia", String.class),
                aviso == null ? EstadoAviso.SIN_AVISO : EstadoAviso.desde(aviso));
    }

    /** Lo que el contrato expone del aviso: los estados terminales de {@code webhook_pasarela} que importan aca. */
    public enum EstadoAviso {
        SIN_AVISO,
        PROCESADO,
        DESCARTADO;

        static EstadoAviso desde(String estadoDelWebhook) {
            return switch (estadoDelWebhook) {
                case "PROCESADO" -> PROCESADO;
                case "DESCARTADO" -> DESCARTADO;
                // RECIBIDO (en curso) u otro: todavia no confirma nada.
                default -> SIN_AVISO;
            };
        }
    }

    public record PagoConOrden(
            UUID pagoId,
            UUID obligacionId,
            UUID grupoId,
            UUID periodoId,
            Dinero monto,
            String referenciaProveedor,
            EstadoAviso estadoAviso) {}
}
