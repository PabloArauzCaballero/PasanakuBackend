package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * {@code retencion_saldo}.
 *
 * <p>Ningun metodo toca {@code cuenta_billetera.saldo_*}: el trigger
 * {@code tg_retencion_sincroniza_saldo} recalcula los dos saldos desde el libro cada
 * vez que una retencion nace o cambia de estado. Escribirlos a mano seria mantener
 * dos verdades sobre el mismo dinero.
 */
@Component
public class RetencionRepositorio {

    public UUID retener(
            DSLContext dsl,
            UUID cuentaId,
            Dinero monto,
            String motivo,
            Optional<UUID> transaccionOrigenId,
            Optional<String> referenciaTipo,
            Optional<UUID> referenciaId,
            Optional<OffsetDateTime> expiraEn,
            OffsetDateTime ahora) {
        return retener(
                dsl,
                cuentaId,
                monto,
                motivo,
                transaccionOrigenId,
                referenciaTipo,
                referenciaId,
                expiraEn,
                Optional.empty(),
                ahora);
    }

    /**
     * MKT Ola 2 (CU-148): la retencion de una compra en la tienda guarda su socio. Es de donde sale el {@code porLiberar}
     * del portal (retenciones vigentes del socio) y a quien le acredita {@code pagarAlAliado}; nunca un SUM sobre las
     * compras de publicidad (regla 91.1.5).
     */
    public UUID retener(
            DSLContext dsl,
            UUID cuentaId,
            Dinero monto,
            String motivo,
            Optional<UUID> transaccionOrigenId,
            Optional<String> referenciaTipo,
            Optional<UUID> referenciaId,
            Optional<OffsetDateTime> expiraEn,
            Optional<UUID> socioComercialId,
            OffsetDateTime ahora) {

        UUID id = UUID.randomUUID();
        // La retencion es parte del libro (R-BIL): la escribe el sistema, no el titular (B8).
        Datos.comoSistema(dsl, () -> {
            dsl.insertInto(DSL.table(DSL.name("nucleo_financiero", "retencion_saldo")))
                    .set(DSL.field("id", UUID.class), id)
                    .set(DSL.field("cuenta_billetera_id", UUID.class), cuentaId)
                    .set(DSL.field("transaccion_origen_id", UUID.class), transaccionOrigenId.orElse(null))
                    .set(DSL.field("motivo", String.class), motivo)
                    .set(DSL.field("referencia_tipo", String.class), referenciaTipo.orElse(null))
                    .set(DSL.field("referencia_id", UUID.class), referenciaId.orElse(null))
                    .set(DSL.field("monto", BigDecimal.class), monto.monto())
                    .set(DSL.field("estado", String.class), "VIGENTE")
                    .set(DSL.field("expira_en", OffsetDateTime.class), expiraEn.orElse(null))
                    .set(DSL.field("socio_comercial_id", UUID.class), socioComercialId.orElse(null))
                    .set(DSL.field("creada_en", OffsetDateTime.class), ahora)
                    .execute();
            return null;
        });
        return id;
    }

    /**
     * La retencion con la moneda de SU cuenta: {@code retencion_saldo} no tiene columna de
     * moneda, y fijar BOB aca (como se hacia) rotulaba en bolivianos el importe retenido
     * de una cuenta en dolares.
     *
     * <p>Se lee como sistema porque la politica de fila no se la muestra a su titular (ADR-093): quien llama valida despues que
     * la billetera sea de quien pide.
     */
    public Optional<Retencion> ver(DSLContext dsl, UUID retencionId) {
        var r = DSL.table(DSL.name("nucleo_financiero", "retencion_saldo")).as("r");
        var c = DSL.table(DSL.name("nucleo_financiero", "cuenta_billetera")).as("c");
        Record fila = Datos.comoSistema(dsl, () -> dsl.select(
                        DSL.field("r.id", UUID.class).as("id"),
                        DSL.field("r.cuenta_billetera_id", UUID.class).as("cuenta_billetera_id"),
                        DSL.field("r.monto", BigDecimal.class).as("monto"),
                        DSL.field("r.motivo", String.class).as("motivo"),
                        DSL.field("r.estado", String.class).as("estado"),
                        DSL.field("r.expira_en", OffsetDateTime.class).as("expira_en"),
                        DSL.field("r.referencia_tipo", String.class).as("referencia_tipo"),
                        DSL.field("r.referencia_id", UUID.class).as("referencia_id"),
                        DSL.field("r.socio_comercial_id", UUID.class).as("socio_comercial_id"),
                        DSL.field("c.moneda", String.class).as("moneda"))
                .from(r)
                .join(c)
                .on(DSL.field("c.id", UUID.class).eq(DSL.field("r.cuenta_billetera_id", UUID.class)))
                .where(DSL.field("r.id", UUID.class).eq(retencionId))
                .fetchOne());
        return Optional.ofNullable(fila)
                .map(f -> new Retencion(
                        f.get("id", UUID.class),
                        f.get("cuenta_billetera_id", UUID.class),
                        Dinero.de(f.get("monto", BigDecimal.class), Moneda.valueOf(f.get("moneda", String.class))),
                        f.get("motivo", String.class),
                        f.get("estado", String.class),
                        Optional.ofNullable(f.get("expira_en", OffsetDateTime.class)),
                        Optional.ofNullable(f.get("referencia_tipo", String.class)),
                        Optional.ofNullable(f.get("referencia_id", UUID.class)),
                        Optional.ofNullable(f.get("socio_comercial_id", UUID.class))));
    }

    /**
     * Cambia el estado, **solo si sigue vigente**.
     *
     * <p>El {@code WHERE estado = 'VIGENTE'} es la barrera de concurrencia: dos
     * liberaciones simultaneas, y la segunda actualiza cero filas. Comprobarlo con un
     * SELECT previo dejaria la ventana entre leer y escribir.
     */
    public boolean cerrar(
            DSLContext dsl,
            UUID retencionId,
            String nuevoEstado,
            Optional<UUID> liberadaPor,
            OffsetDateTime ahora,
            boolean porElTitular) {
        return Datos.comoSistema(dsl, () -> dsl.update(DSL.table(DSL.name("nucleo_financiero", "retencion_saldo")))
                        .set(DSL.field("estado", String.class), nuevoEstado)
                        .set(DSL.field("liberada_por", UUID.class), liberadaPor.orElse(null))
                        .set(DSL.field("liberada_en", OffsetDateTime.class), ahora)
                        // R-BIL-40: pagar al negocio (la entrega con codigo) cierra el reclamo abierto en la misma
                        // escritura.
                        .set(
                                DSL.field("reclamo_resuelto_en", OffsetDateTime.class),
                                DSL.when(DSL.field("reclamo_id").isNotNull(), DSL.val(ahora)))
                        .where(DSL.field("id", UUID.class).eq(retencionId))
                        .and(DSL.field("estado").eq("VIGENTE"))
                        // CORR-C H5 (revision F1): una retencion con la entrega ya confirmada solo se EJECUTA. Ni el
                        // titular por /cierre ni ninguna otra ruta la libera: la precondicion va en la escritura.
                        .and(
                                "LIBERADA".equals(nuevoEstado)
                                        ? DSL.field("ejecucion_pendiente", Boolean.class)
                                                .isFalse()
                                                .and(DSL.field("reclamo_id").isNull())
                                        : DSL.noCondition())
                        // CORR-C H5 (revision F1-bis): una retencion de compra a un aliado la cierra SOLO su flujo
                        // dueno (pagarAlAliado, liberarRetencionDeCompra o el vencimiento), nunca el titular por
                        // /cierre, con ningun desenlace. Tambien en la escritura: sin esto, EJECUTADA del titular
                        // sobre una compra confirmada devolvia la plata sin asiento y el aliado no cobraba.
                        .and(
                                porElTitular
                                        ? DSL.field("motivo", String.class).ne(MOTIVO_DE_FLUJO_DUENO)
                                        : DSL.noCondition())
                        // F1.L4.M21 (IDCU-DINERO-037): la retencion de un retiro la cierra SOLO su orden, nunca el
                        // titular por /cierre: la precondicion va en la escritura, igual que las dos de arriba. Se
                        // limita a ORDEN_RETIRO y no a toda referencia porque `inversiones` cierra las suyas por este
                        // mismo endpoint (pacto CU13PactoInversionesTest): romperlo seria un cambio incompatible
                        // (98.1.3).
                        .and(
                                porElTitular
                                        ? DSL.field("referencia_tipo", String.class)
                                                .isDistinctFrom(REFERENCIA_DE_RETIRO)
                                        : DSL.noCondition())
                        .execute())
                > 0;
    }

    /** F1.L4.M21: la referencia de la retencion de un retiro. Esta no vence: la cierra su orden (R-BIL-38). */
    public static final String REFERENCIA_DE_RETIRO = "ORDEN_RETIRO";

    /** El motivo cuyas retenciones no cierra el titular (revision F1-bis). */
    public static final String MOTIVO_DE_FLUJO_DUENO = "COMPRA_A_ALIADO";

    /** Por que {@link #cerrar} no toco la fila: otra operacion gano, o la entrega ya se confirmo (F1). */
    public String motivoDeNoCierre(DSLContext dsl, UUID retencionId) {
        return ver(dsl, retencionId).filter(r -> "VIGENTE".equals(r.estado())).isPresent()
                ? "La entrega de esa compra ya se confirmo: la retencion solo se puede pagar."
                : "Otra operacion cerro esa retencion primero.";
    }

    /**
     * Las que ya pasaron su fecha: las libera el trabajo programado, no una consulta.
     *
     * <p>Quedan **LIBERADA** y no VENCIDA porque asi lo pide el criterio de aceptacion
     * del caso de uso. El enum de la base admite las dos, pero para la persona el
     * efecto es el mismo —su plata vuelve a estar disponible— y usar el estado que la
     * ficha nombra evita que dos partes del sistema llamen distinto a lo mismo.
     */
    public int vencerLasCaducadas(DSLContext dsl, OffsetDateTime ahora) {
        return vencerLasCaducadasDevolviendo(dsl, ahora).size();
    }

    /**
     * Las que vencio, con lo que hace falta para avisar a quien las motivo (evento {@code retencion_liberada}).
     *
     * <p>CORR-C H5 (REV-C R-C-04a): una retencion con {@code ejecucion_pendiente} NO vence: su entrega ya se confirmo
     * y el pago esta en curso; liberarla le devolveria a la persona una plata que ya le corresponde al aliado.
     */
    public List<Liberada> vencerLasCaducadasDevolviendo(DSLContext dsl, OffsetDateTime ahora) {
        return dsl.update(DSL.table(DSL.name("nucleo_financiero", "retencion_saldo")))
                .set(DSL.field("estado", String.class), "LIBERADA")
                .set(DSL.field("liberada_en", OffsetDateTime.class), ahora)
                .where(DSL.field("estado").eq("VIGENTE"))
                .and(DSL.field("expira_en").isNotNull())
                .and(DSL.field("expira_en", OffsetDateTime.class).lt(ahora))
                .and(DSL.field("ejecucion_pendiente", Boolean.class).isFalse())
                .and(DSL.field("reclamo_id").isNull()) // en reclamo no vence: decide soporte (R-BIL-40)
                // F1.L4.M21: la retencion de un retiro no vence por politica; la cierra su orden (R-BIL-38).
                .and(DSL.field("referencia_tipo", String.class).isDistinctFrom(REFERENCIA_DE_RETIRO))
                .returning(
                        DSL.field("id", UUID.class),
                        DSL.field("cuenta_billetera_id", UUID.class),
                        DSL.field("monto", BigDecimal.class),
                        DSL.field("motivo", String.class),
                        DSL.field("referencia_tipo", String.class),
                        DSL.field("referencia_id", UUID.class))
                .fetch()
                .map(f -> new Liberada(
                        f.get(DSL.field("id", UUID.class)),
                        f.get(DSL.field("cuenta_billetera_id", UUID.class)),
                        f.get(DSL.field("monto", BigDecimal.class)),
                        f.get(DSL.field("motivo", String.class)),
                        Optional.ofNullable(f.get(DSL.field("referencia_tipo", String.class))),
                        Optional.ofNullable(f.get(DSL.field("referencia_id", UUID.class)))));
    }

    /**
     * CORR-C H5: marca que la ejecucion de esta retencion esta en curso, para que el vencimiento no la libere. Solo
     * sobre una VIGENTE (la precondicion en la escritura); repetirla no cambia nada.
     */
    public boolean marcarEjecucionPendiente(DSLContext dsl, UUID retencionId) {
        return Datos.comoSistema(dsl, () -> dsl.update(DSL.table(DSL.name("nucleo_financiero", "retencion_saldo")))
                        .set(DSL.field("ejecucion_pendiente", Boolean.class), true)
                        .where(DSL.field("id", UUID.class).eq(retencionId))
                        .and(DSL.field("estado").eq("VIGENTE"))
                        .execute())
                > 0;
    }

    public record Liberada(
            UUID id,
            UUID cuentaId,
            BigDecimal monto,
            String motivo,
            Optional<String> referenciaTipo,
            Optional<UUID> referenciaId) {}

    /** Los dias de vigencia que fija la politica de la cuenta. */
    public int diasDeVigencia(DSLContext dsl, UUID cuentaId) {
        Integer dias = dsl.select(
                        DSL.field("p.dias_vigencia_retencion", Integer.class).as("dias"))
                .from(DSL.table(DSL.name("nucleo_financiero", "cuenta_billetera"))
                        .as("c"))
                .join(DSL.table(DSL.name("nucleo_financiero", "politica_billetera"))
                        .as("p"))
                .on(DSL.field("c.politica_billetera_id", UUID.class).eq(DSL.field("p.id", UUID.class)))
                .where(DSL.field("c.id", UUID.class).eq(cuentaId))
                .fetchOne(DSL.field("dias", Integer.class));
        if (dias == null) {
            // Sin politica no se inventa un plazo: retener sin saber por cuanto es
            // justo lo que R-BIL-08 quiere impedir.
            throw new IllegalStateException("La cuenta no tiene politica de billetera: no hay plazo que aplicar");
        }
        return dias;
    }

    public record Retencion(
            UUID id,
            UUID cuentaId,
            Dinero monto,
            String motivo,
            String estado,
            Optional<OffsetDateTime> expiraEn,
            Optional<String> referenciaTipo,
            Optional<UUID> referenciaId,
            Optional<UUID> socioComercialId) {}
}
