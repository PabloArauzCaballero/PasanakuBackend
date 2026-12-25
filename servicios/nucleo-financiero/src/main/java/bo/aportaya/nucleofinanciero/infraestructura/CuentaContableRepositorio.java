package bo.aportaya.nucleofinanciero.infraestructura;

import static bo.aportaya.nucleofinanciero.generado.Tables.CUENTA_CONTABLE;

import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * El plan de cuentas. Solo lectura: {@code cuenta_contable.saldo} lo deriva el motor
 * desde {@code movimiento_contable} (R-CTB-09), igual que el saldo de billetera desde
 * R-BIL-16. Un método que lo escribiera acá volvería a poner en la aplicación una
 * garantía que ya vive en la base.
 */
@Component
public class CuentaContableRepositorio {

    /**
     * {@code R-CTB-02} vive en la base; acá solo se resuelve el código a su identificador y
     * a su moneda (R-CTB-10: una cuenta es de una sola moneda).
     */
    public record CuentaEncontrada(UUID id, String moneda) {}

    public Optional<CuentaEncontrada> porCodigo(DSLContext dsl, String codigo) {
        return dsl.select(CUENTA_CONTABLE.ID, CUENTA_CONTABLE.MONEDA)
                .from(CUENTA_CONTABLE)
                .where(CUENTA_CONTABLE.CODIGO.eq(codigo))
                .fetchOptional(r -> new CuentaEncontrada(r.value1(), r.value2()));
    }

    /** El codigo del plan de una cuenta del mayor ya resuelta por identificador (la de una billetera de sistema). */
    public Optional<String> codigoDe(DSLContext dsl, UUID cuentaContableId) {
        return dsl.select(CUENTA_CONTABLE.CODIGO)
                .from(CUENTA_CONTABLE)
                .where(CUENTA_CONTABLE.ID.eq(cuentaContableId))
                .fetchOptional(CUENTA_CONTABLE.CODIGO);
    }

    /** El codigo de una cuenta de gasto elegida en el ERP; vacio si no es de egreso, de movimiento y de esa moneda. */
    public Optional<String> gastoDeMovimiento(DSLContext dsl, UUID id, String moneda) {
        return dsl.select(CUENTA_CONTABLE.CODIGO)
                .from(CUENTA_CONTABLE)
                .where(CUENTA_CONTABLE.ID.eq(id))
                .and(CUENTA_CONTABLE.TIPO.eq("EGRESO"))
                .and(CUENTA_CONTABLE.ES_CUENTA_DE_MOVIMIENTO.isTrue())
                .and(CUENTA_CONTABLE.MONEDA.eq(moneda))
                .fetchOptional(CUENTA_CONTABLE.CODIGO);
    }

    /**
     * Toma todas las cuentas de un asiento antes de su primera linea y siempre en el mismo orden. El motor recalcula el saldo
     * de cada cuenta al insertar la linea (R-CTB-09): sin esto, un asiento de personas a grupos y otro de grupos a personas se
     * esperan en circulo y uno de los dos falla entero.
     */
    public void bloquear(DSLContext dsl, Collection<UUID> ids) {
        dsl.select(CUENTA_CONTABLE.ID)
                .from(CUENTA_CONTABLE)
                .where(CUENTA_CONTABLE.ID.in(ids))
                .orderBy(CUENTA_CONTABLE.ID)
                .forNoKeyUpdate()
                .fetch();
    }
}
