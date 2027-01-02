package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.nucleofinanciero.dominio.MotivoSinAcreditar;
import bo.aportaya.nucleofinanciero.dominio.RecargaSinAcreditar;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/** {@code nucleo_financiero.recarga_sin_acreditar} (R-BIL-42): lo recibido no se edita; sale de PENDIENTE una sola vez. */
@Component
public class RecargaSinAcreditarRepositorio {

    public static final String PENDIENTE = "PENDIENTE";
    public static final String ACREDITADA = "ACREDITADA";
    public static final String ANULADA = "ANULADA";

    private static final org.jooq.Table<Record> TABLA =
            DSL.table(DSL.name("nucleo_financiero", "recarga_sin_acreditar"));

    public void insertar(DSLContext dsl, RecargaSinAcreditar r) {
        dsl.insertInto(TABLA)
                .set(DSL.field("id", UUID.class), r.id())
                .set(DSL.field("orden_recarga_id", UUID.class), r.ordenId())
                .set(DSL.field("cuenta_billetera_id", UUID.class), r.cuentaId())
                .set(DSL.field("transaccion_proveedor", String.class), r.transaccionProveedor())
                .set(DSL.field("monto", BigDecimal.class), r.monto().monto())
                .set(DSL.field("moneda", String.class), r.monto().moneda().name())
                .set(DSL.field("motivo", String.class), r.motivo().name())
                .set(DSL.field("estado", String.class), PENDIENTE)
                .set(DSL.field("asiento_contable_id", UUID.class), r.asientoId().orElse(null))
                .set(DSL.field("pagada_en", OffsetDateTime.class), r.pagadaEn())
                .set(DSL.field("recibida_en", OffsetDateTime.class), r.recibidaEn())
                .execute();
    }

    /** La de ese cobro del banco, si ya se registro: la repeticion no deja otra fila. */
    public Optional<RecargaSinAcreditar> porTransaccion(DSLContext dsl, String transaccionProveedor) {
        return dsl.selectFrom(TABLA)
                .where(DSL.field("transaccion_proveedor", String.class).eq(transaccionProveedor))
                .fetchOptional(RecargaSinAcreditarRepositorio::leer);
    }

    /** Lo registrado para esa orden. Quien llama ya comprobo de quien es: la politica de fila solo lo deja leer al sistema. */
    public List<RecargaSinAcreditar> deLaOrden(DSLContext dsl, UUID ordenId) {
        return dsl.selectFrom(TABLA)
                .where(DSL.field("orden_recarga_id", UUID.class).eq(ordenId))
                .fetch(RecargaSinAcreditarRepositorio::leer);
    }

    /** Con candado: dos personas no la resuelven a la vez. */
    public Optional<RecargaSinAcreditar> bloquear(DSLContext dsl, UUID id) {
        return dsl.selectFrom(TABLA)
                .where(DSL.field("id", UUID.class).eq(id))
                .forUpdate()
                .fetchOptional(RecargaSinAcreditarRepositorio::leer);
    }

    /** {@code false} si ya no estaba PENDIENTE: la precondicion va en la escritura. */
    public boolean cerrar(DSLContext dsl, UUID id, String estado, UUID transaccionId, OffsetDateTime ahora) {
        return dsl.update(TABLA)
                        .set(DSL.field("estado", String.class), estado)
                        .set(DSL.field("transaccion_id", UUID.class), transaccionId)
                        .set(DSL.field("resuelta_en", OffsetDateTime.class), ahora)
                        .where(DSL.field("id", UUID.class).eq(id))
                        .and(DSL.field("estado", String.class).eq(PENDIENTE))
                        .execute()
                == 1;
    }

    /** De la mas nueva a la mas vieja, con desempate por identificador. {@code despuesDe}: la ultima de la pagina anterior. */
    public List<RecargaSinAcreditar> listar(DSLContext dsl, String estado, Optional<UUID> despuesDe, int limite) {
        Condition donde = DSL.field("estado", String.class).eq(estado);
        if (despuesDe.isPresent()) {
            donde = donde.and(
                    "(recibida_en, id) < (SELECT u.recibida_en, u.id FROM nucleo_financiero.recarga_sin_acreditar u WHERE u.id = ?)",
                    despuesDe.get());
        }
        return dsl.selectFrom(TABLA)
                .where(donde)
                .orderBy(DSL.field("recibida_en").desc(), DSL.field("id").desc())
                .limit(limite)
                .fetch(RecargaSinAcreditarRepositorio::leer);
    }

    private static RecargaSinAcreditar leer(Record f) {
        return new RecargaSinAcreditar(
                f.get("id", UUID.class),
                f.get("orden_recarga_id", UUID.class),
                f.get("cuenta_billetera_id", UUID.class),
                f.get("transaccion_proveedor", String.class),
                Dinero.de(f.get("monto", BigDecimal.class), Moneda.valueOf(f.get("moneda", String.class))),
                MotivoSinAcreditar.valueOf(f.get("motivo", String.class)),
                f.get("estado", String.class),
                Optional.ofNullable(f.get("asiento_contable_id", UUID.class)),
                f.get("pagada_en", OffsetDateTime.class).withOffsetSameInstant(ZoneOffset.UTC),
                f.get("recibida_en", OffsetDateTime.class).withOffsetSameInstant(ZoneOffset.UTC),
                Optional.ofNullable(f.get("resuelta_en", OffsetDateTime.class)));
    }
}
