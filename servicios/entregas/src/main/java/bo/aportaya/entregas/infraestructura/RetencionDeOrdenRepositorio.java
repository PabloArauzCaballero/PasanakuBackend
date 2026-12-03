package bo.aportaya.entregas.infraestructura;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.JSONB;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * R10-18 · la orden de desembolso que no puede seguir hacia la plata: retenerla, anularla y dejar la incidencia que
 * una persona resuelve. La barrera es la base ({@code tg_orden_desembolso_cuenta_verificada}, R-DES-02 / R-DES-07);
 * esto da el camino ordenado y el mensaje del contrato antes de que el trigger lo corte.
 */
@Component
public class RetencionDeOrdenRepositorio {

    private static final String TIPO = "CUENTA_DESTINO_NO_VERIFICADA";

    /** La incidencia de la orden detenida con pago informado (R10-18). */
    public static final String TIPO_CUENTA = TIPO;

    /** R10-40 · el proveedor confirmo la cancelacion de una orden cuyo pago ya habia confirmado: se contradice. */
    public static final String TIPO_CONTRADICCION = "BENEFICIARIO_NO_RECIBIO";

    /** R10-33 · la orden se quedo sin intentos con desenlace desconocido: tipo del catalogo existente de incidencias. */
    public static final String TIPO_DESENLACE = "DESEMBOLSO_RECHAZADO";

    /** R10-37 · el proveedor informo un monto distinto del de la orden. */
    public static final String TIPO_MONTO = "MONTO_NO_COINCIDE";

    /** R10-37 · otro pago informado sobre una orden ya acreditada. */
    public static final String TIPO_DUPLICADO = "ENTREGA_DUPLICADA";

    private static <T> Optional<T> valor(DSLContext dsl, Class<T> tipo, String sql, Object... parametros) {
        var fila = dsl.fetchOne(sql, parametros);
        return fila == null ? Optional.empty() : Optional.ofNullable(fila.get(0, tipo));
    }

    /** Vacio si la cuenta sigue apta para esa entrega; si no, el motivo (un codigo, nunca un dato de la cuenta). */
    public Optional<String> motivoNoApta(DSLContext dsl, UUID cuentaId, UUID entregaId) {
        return valor(dsl, String.class, "SELECT entregas.fn_des_cuenta_no_apta(?, ?)", cuentaId, entregaId);
    }

    /**
     * Pasa la orden a RETENIDA desde un estado vivo. Con {@code referenciaProveedor}: el proveedor informo el pago y
     * queda anotado (una retenida con pago informado ya no se anula).
     */
    public boolean retener(DSLContext dsl, UUID ordenId, List<String> desde, String referenciaProveedor) {
        var cambio = dsl.update(DSL.table(DSL.name("entregas", "orden_desembolso")))
                .set(DSL.field("estado", String.class), "RETENIDA");
        if (referenciaProveedor != null) {
            cambio = cambio.set(DSL.field("referencia_proveedor", String.class), referenciaProveedor);
        }
        return cambio.where(DSL.field("id", UUID.class)
                                .eq(ordenId)
                                .and(DSL.field("estado", String.class).in(desde)))
                        .execute()
                == 1;
    }

    /** Anota el pago que el proveedor informo sobre una orden ya detenida (RETENIDA o CANCELADA). */
    public void anotarPagoInformado(DSLContext dsl, UUID ordenId, String referenciaProveedor) {
        dsl.update(DSL.table(DSL.name("entregas", "orden_desembolso")))
                .set(DSL.field("referencia_proveedor", String.class), referenciaProveedor)
                .where(DSL.field("id", UUID.class).eq(ordenId))
                .and(DSL.field("referencia_proveedor", String.class).isNull())
                .execute();
    }

    public Optional<String> pagoInformado(DSLContext dsl, UUID ordenId) {
        return valor(
                dsl, String.class, "SELECT referencia_proveedor FROM entregas.orden_desembolso WHERE id = ?", ordenId);
    }

    public Optional<UUID> anuladaPor(DSLContext dsl, UUID ordenId) {
        return valor(dsl, UUID.class, "SELECT anulada_por FROM entregas.orden_desembolso WHERE id = ?", ordenId);
    }

    /** Quien emitio la orden de la entrega: R-SEG-04 no le deja anularla. */
    public Optional<UUID> ejecutorDe(DSLContext dsl, UUID entregaId) {
        return valor(dsl, UUID.class, "SELECT ejecutada_por FROM entregas.entrega_fondo WHERE id = ?", entregaId);
    }

    /**
     * R10-23 · la orden llego al proveedor y su resultado no se conoce: tiene un intento PENDIENTE o TIMEOUT. Esa orden
     * puede pagarse tarde, asi que no se anula sin que el proveedor confirme la cancelacion.
     */
    public boolean llegoAlProveedor(DSLContext dsl, UUID ordenId) {
        return dsl.fetchExists(DSL.selectOne()
                .from(DSL.table(DSL.name("entregas", "intento_desembolso")))
                .where(DSL.field("orden_desembolso_id", UUID.class).eq(ordenId))
                .and(DSL.field("resultado", String.class).in("PENDIENTE", "TIMEOUT")));
    }

    /** R10-23 · RETENIDA → ANULACION_PENDIENTE: sigue viva (la entrega no admite otra orden) hasta que el proveedor conteste. */
    public boolean pedirAnulacion(DSLContext dsl, UUID ordenId, UUID anuladaPor, String motivo, OffsetDateTime ahora) {
        return dsl.update(DSL.table(DSL.name("entregas", "orden_desembolso")))
                        .set(DSL.field("estado", String.class), "ANULACION_PENDIENTE")
                        .set(DSL.field("anulada_por", UUID.class), anuladaPor)
                        .set(DSL.field("anulada_en", OffsetDateTime.class), ahora)
                        .set(DSL.field("motivo_anulacion", String.class), motivo)
                        .where(DSL.field("id", UUID.class).eq(ordenId))
                        .and(DSL.field("estado", String.class).eq("RETENIDA"))
                        .and(DSL.field("referencia_proveedor", String.class).isNull())
                        .execute()
                == 1;
    }

    /** R10-23 · el proveedor confirmo la cancelacion: ANULACION_PENDIENTE → CANCELADA con su referencia. */
    public boolean confirmarAnulacion(DSLContext dsl, UUID ordenId, String referenciaCancelacion) {
        return dsl.update(DSL.table(DSL.name("entregas", "orden_desembolso")))
                        .set(DSL.field("estado", String.class), "CANCELADA")
                        .set(DSL.field("cancelacion_proveedor_ref", String.class), referenciaCancelacion)
                        .where(DSL.field("id", UUID.class).eq(ordenId))
                        .and(DSL.field("estado", String.class).eq("ANULACION_PENDIENTE"))
                        .and(DSL.field("referencia_proveedor", String.class).isNull())
                        .execute()
                == 1;
    }

    /** R10-23 · el proveedor no cancela (o informo el pago): ANULACION_PENDIENTE → RETENIDA, sin datos de anulacion. */
    public boolean volverARetenida(DSLContext dsl, UUID ordenId) {
        return dsl.update(DSL.table(DSL.name("entregas", "orden_desembolso")))
                        .set(DSL.field("estado", String.class), "RETENIDA")
                        .setNull(DSL.field("anulada_por", UUID.class))
                        .setNull(DSL.field("anulada_en", OffsetDateTime.class))
                        .setNull(DSL.field("motivo_anulacion", String.class))
                        .where(DSL.field("id", UUID.class).eq(ordenId))
                        .and(DSL.field("estado", String.class).eq("ANULACION_PENDIENTE"))
                        .execute()
                == 1;
    }

    /**
     * La precondicion va en la escritura: solo una RETENIDA sin pago informado (regla 96.3.2). Sin intento abierto: la
     * que llego al proveedor pasa por {@link #pedirAnulacion} (y la base lo exige, R-DES-07).
     */
    public boolean anular(DSLContext dsl, UUID ordenId, UUID anuladaPor, String motivo, OffsetDateTime ahora) {
        return dsl.update(DSL.table(DSL.name("entregas", "orden_desembolso")))
                        .set(DSL.field("estado", String.class), "CANCELADA")
                        .set(DSL.field("anulada_por", UUID.class), anuladaPor)
                        .set(DSL.field("anulada_en", OffsetDateTime.class), ahora)
                        .set(DSL.field("motivo_anulacion", String.class), motivo)
                        .where(DSL.field("id", UUID.class).eq(ordenId))
                        .and(DSL.field("estado", String.class).eq("RETENIDA"))
                        .and(DSL.field("referencia_proveedor", String.class).isNull())
                        .execute()
                == 1;
    }

    /** La abre el sistema (R-DES-06: sin autor, {@code origen = SISTEMA}). La descripcion no lleva datos de cuenta. */
    public UUID abrirIncidencia(
            DSLContext dsl,
            UUID entregaId,
            UUID ordenId,
            String severidad,
            String descripcion,
            int slaHoras,
            OffsetDateTime ahora) {
        return abrirIncidencia(dsl, entregaId, ordenId, TIPO, severidad, descripcion, slaHoras, ahora);
    }

    public UUID abrirIncidencia(
            DSLContext dsl,
            UUID entregaId,
            UUID ordenId,
            String tipo,
            String severidad,
            String descripcion,
            int slaHoras,
            OffsetDateTime ahora) {
        return insertar(
                dsl,
                entregaId,
                tipo,
                severidad,
                descripcion,
                slaHoras,
                ahora,
                DSL.field("?::jsonb", JSONB.class, JSONB.valueOf("[{\"ordenId\":\"" + ordenId + "\"}]")));
    }

    /** R10-37 · con la referencia del proveedor en la evidencia (armada por la base: la referencia es texto ajeno). */
    public UUID abrirIncidencia(
            DSLContext dsl,
            UUID entregaId,
            UUID ordenId,
            String referenciaProveedor,
            String tipo,
            String severidad,
            String descripcion,
            int slaHoras,
            OffsetDateTime ahora) {
        return insertar(
                dsl,
                entregaId,
                tipo,
                severidad,
                descripcion,
                slaHoras,
                ahora,
                DSL.field(
                        "jsonb_build_array(jsonb_build_object('ordenId', ?::text, 'referenciaProveedor', ?::text))",
                        JSONB.class,
                        ordenId.toString(),
                        referenciaProveedor));
    }

    /** R10-37 · ¿ya hay una incidencia de ese tipo por esa referencia del proveedor sobre esa orden? (una sola) */
    public boolean hayIncidenciaDeReferencia(DSLContext dsl, UUID ordenId, String tipo, String referenciaProveedor) {
        return dsl.fetchExists(DSL.selectOne()
                .from(DSL.table(DSL.name("entregas", "incidencia_entrega")))
                .where(DSL.field("tipo", String.class).eq(tipo))
                .and(DSL.condition(
                        "evidencias @> jsonb_build_array(jsonb_build_object('ordenId', ?::text,"
                                + " 'referenciaProveedor', ?::text))",
                        ordenId.toString(),
                        referenciaProveedor)));
    }

    /**
     * R10-37 · la RETENIDA lo esta por desenlace desconocido (R10-33 le abrio su incidencia) y no tiene un monto en
     * discusion: solo esa se concilia sola cuando el proveedor confirma el pago.
     */
    public boolean retenidaPorDesenlace(DSLContext dsl, UUID ordenId) {
        var deLaOrden = DSL.condition("evidencias @> ?::jsonb", JSONB.valueOf("[{\"ordenId\":\"" + ordenId + "\"}]"));
        var incidencias = DSL.table(DSL.name("entregas", "incidencia_entrega"));
        return dsl.fetchExists(DSL.selectOne()
                        .from(incidencias)
                        .where(DSL.field("tipo", String.class).eq(TIPO_DESENLACE))
                        .and(deLaOrden))
                && !dsl.fetchExists(DSL.selectOne()
                        .from(incidencias)
                        .where(DSL.field("tipo", String.class).eq(TIPO_MONTO))
                        .and(deLaOrden));
    }

    private UUID insertar(
            DSLContext dsl,
            UUID entregaId,
            String tipo,
            String severidad,
            String descripcion,
            int slaHoras,
            OffsetDateTime ahora,
            org.jooq.Field<JSONB> evidencias) {
        UUID id = UUID.randomUUID();
        dsl.insertInto(DSL.table(DSL.name("entregas", "incidencia_entrega")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("entrega_id", UUID.class), entregaId)
                .set(DSL.field("tipo", String.class), tipo)
                .set(DSL.field("severidad", String.class), severidad)
                .set(DSL.field("descripcion", String.class), descripcion)
                .set(DSL.field("origen", String.class), "SISTEMA")
                .set(DSL.field("estado", String.class), "ABIERTA")
                .set(DSL.field("sla_horas", Short.class), (short) slaHoras)
                .set(DSL.field("fecha_limite_sla", OffsetDateTime.class), ahora.plusHours(slaHoras))
                .set(DSL.field("evidencias", JSONB.class), evidencias)
                .set(DSL.field("abierta_en", OffsetDateTime.class), ahora)
                .execute();
        return id;
    }

    /** Al anular, las incidencias abiertas de la cuenta de esa entrega quedan resueltas con el motivo. */
    public int resolverIncidencias(DSLContext dsl, UUID entregaId, String resolucion, OffsetDateTime ahora) {
        return dsl.update(DSL.table(DSL.name("entregas", "incidencia_entrega")))
                .set(DSL.field("estado", String.class), "RESUELTA")
                .set(DSL.field("resolucion", String.class), resolucion)
                .set(DSL.field("resuelta_en", OffsetDateTime.class), ahora)
                .where(DSL.field("entrega_id", UUID.class).eq(entregaId))
                .and(DSL.field("tipo", String.class).eq(TIPO))
                .and(DSL.field("estado", String.class).in("ABIERTA", "EN_GESTION", "ESCALADA"))
                .execute();
    }

    /** R10-42 · al acreditar, las incidencias de cuenta («recupero») de ESA orden quedan resueltas (no las de otras). */
    public int resolverIncidenciasDeCuentaDeOrden(
            DSLContext dsl, UUID ordenId, String resolucion, OffsetDateTime ahora) {
        return dsl.update(DSL.table(DSL.name("entregas", "incidencia_entrega")))
                .set(DSL.field("estado", String.class), "RESUELTA")
                .set(DSL.field("resolucion", String.class), resolucion)
                .set(DSL.field("resuelta_en", OffsetDateTime.class), ahora)
                .where(DSL.field("tipo", String.class).eq(TIPO))
                .and(DSL.field("estado", String.class).in("ABIERTA", "EN_GESTION", "ESCALADA"))
                .and(DSL.condition(
                        "evidencias @> jsonb_build_array(jsonb_build_object('ordenId', ?::text))", ordenId.toString()))
                .execute();
    }

    /** R10-33 · al anular la orden, su incidencia de desenlace desconocido queda resuelta (solo la de ESA orden). */
    public int resolverIncidenciaDeDesenlace(DSLContext dsl, UUID ordenId, String resolucion, OffsetDateTime ahora) {
        return dsl.update(DSL.table(DSL.name("entregas", "incidencia_entrega")))
                .set(DSL.field("estado", String.class), "RESUELTA")
                .set(DSL.field("resolucion", String.class), resolucion)
                .set(DSL.field("resuelta_en", OffsetDateTime.class), ahora)
                .where(DSL.field("tipo", String.class).eq(TIPO_DESENLACE))
                .and(DSL.field("estado", String.class).in("ABIERTA", "EN_GESTION", "ESCALADA"))
                .and(DSL.condition("evidencias @> ?::jsonb", JSONB.valueOf("[{\"ordenId\":\"" + ordenId + "\"}]")))
                .execute();
    }
}
