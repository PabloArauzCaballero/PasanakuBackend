package bo.aportaya.entregas.infraestructura;

import bo.aportaya.entregas.dominio.CuentaPorDecidir;
import bo.aportaya.entregas.dominio.RechazoPrevio;
import bo.aportaya.plataforma.dominio.TextoSinDatosPersonales;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.JSONB;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * P-25 · {@code entregas.verificacion_cuenta_destino} (append-only) y el paso de la cuenta a su estado decidido.
 *
 * <p>La barrera de una decision de primera mano por cuenta, de una revision por decision (P-25b, R10-27), por
 * {@code jti} y por {@code Idempotency-Key} son los indices UNICOS: el {@code INSERT ... ON CONFLICT DO NOTHING} es la
 * prueba, no un {@code SELECT} previo (regla 91.2.4). Nada de aca lee ni devuelve el numero de la cuenta.
 */
@Component
public class VerificacionDeCuentaRepositorio {

    private static final org.jooq.Table<?> TABLA = DSL.table(DSL.name("entregas", "verificacion_cuenta_destino"));
    private static final org.jooq.Table<?> CUENTA = DSL.table(DSL.name("entregas", "cuenta_bancaria_beneficiario"));

    /** La decision guardada con esa clave, si ya existe (reintento). */
    public Optional<Decision> porClave(DSLContext dsl, String clave) {
        return dsl.select(campos())
                .from(TABLA)
                .where(DSL.field("clave_idempotencia", String.class).eq(clave))
                .fetchOptional(this::aDecision);
    }

    /** La decision de primera mano sobre la cuenta (no una revision), si existe. */
    public Optional<Decision> deLaCuenta(DSLContext dsl, UUID cuentaId) {
        return dsl.select(campos())
                .from(TABLA)
                .where(DSL.field("cuenta_destino_id", UUID.class).eq(cuentaId))
                .and(DSL.field("revisa_a_id", UUID.class).isNull())
                .fetchOptional(this::aDecision);
    }

    /** P-25b · la decision RECHAZADA que la cuenta tiene como referencia: la que una revision vuelve a decidir. */
    public Optional<Decision> rechazoVigente(DSLContext dsl, UUID cuentaId) {
        return dsl.select(campos())
                .from(TABLA)
                .where(DSL.field("cuenta_destino_id", UUID.class).eq(cuentaId))
                .and(DSL.field("decision", String.class).eq("RECHAZADA"))
                .and(DSL.field("id")
                        .cast(String.class)
                        .eq(DSL.select(DSL.field("verificacion_ref", String.class))
                                .from(CUENTA)
                                .where(DSL.field("id", UUID.class).eq(cuentaId))))
                .fetchOptional(this::aDecision);
    }

    /** Por que se rechazo y sobre que datos, sin lo que parezca un numero: el motivo tambien se escribe a mano. */
    public RechazoPrevio rechazo(DSLContext dsl, Decision d) {
        return dsl.select(
                        DSL.field("entidad_decidida", String.class),
                        DSL.field("tipo_decidido", String.class),
                        DSL.field("moneda_decidida", String.class))
                .from(TABLA)
                .where(DSL.field("id", UUID.class).eq(d.id()))
                .fetchSingle(r ->
                        new RechazoPrevio(TextoSinDatosPersonales.de(d.motivo()), r.value1(), r.value2(), r.value3()));
    }

    /** EN_REVISION sin decision detras → PENDIENTE, sin referencia: la base exige revisar algo o decidir una PENDIENTE (R-DES-08). */
    public void volverAPendiente(DSLContext dsl, UUID cuentaId) {
        dsl.update(CUENTA)
                .set(DSL.field("estado_verificacion", String.class), "PENDIENTE")
                .setNull(DSL.field("verificacion_ref", String.class))
                .where(DSL.field("id", UUID.class).eq(cuentaId))
                .and(DSL.field("estado_verificacion", String.class).eq("EN_REVISION"))
                .execute();
    }

    /** P-25b · la revision que ya se tomo sobre esa decision, si existe (una sola: uq de {@code revisa_a_id}). */
    public Optional<Decision> revisionDe(DSLContext dsl, UUID decisionId) {
        return dsl.select(campos())
                .from(TABLA)
                .where(DSL.field("revisa_a_id", UUID.class).eq(decisionId))
                .fetchOptional(this::aDecision);
    }

    /** El jti ya consumido por otra decision. */
    public boolean jtiUsado(DSLContext dsl, UUID jti) {
        return dsl.fetchExists(TABLA, DSL.field("jti", UUID.class).eq(jti));
    }

    /** La cuenta como la ve quien la va a decidir. */
    public Optional<CuentaPorDecidir> ver(DSLContext dsl, UUID cuentaId) {
        return laCuenta(dsl, cuentaId).fetchOptional(VerificacionDeCuentaRepositorio::aCuenta);
    }

    /** Bloquea la cuenta para decidir sobre ella (dos operadores a la vez: uno decide, el otro ve la decision). */
    public Optional<CuentaPorDecidir> bloquear(DSLContext dsl, UUID cuentaId) {
        return laCuenta(dsl, cuentaId).forUpdate().fetchOptional(VerificacionDeCuentaRepositorio::aCuenta);
    }

    private static org.jooq.SelectConditionStep<?> laCuenta(DSLContext dsl, UUID cuentaId) {
        return dsl.select(
                        DSL.field("id"),
                        DSL.field("usuario_id"),
                        DSL.field("hash_numero_cuenta"),
                        DSL.field("numero_enmascarado"),
                        DSL.field("entidad_financiera"),
                        DSL.field("tipo_cuenta"),
                        DSL.field("moneda"),
                        DSL.field("titular_nombre"),
                        DSL.field("titular_documento"),
                        DSL.field("estado_verificacion"),
                        DSL.field("verificacion_ref"))
                .from(CUENTA)
                .where(DSL.field("id", UUID.class).eq(cuentaId));
    }

    private static CuentaPorDecidir aCuenta(org.jooq.Record r) {
        return new CuentaPorDecidir(
                r.get("id", UUID.class),
                r.get("usuario_id", UUID.class),
                r.get("hash_numero_cuenta", String.class),
                r.get("numero_enmascarado", String.class),
                r.get("entidad_financiera", String.class),
                r.get("tipo_cuenta", String.class),
                r.get("moneda", String.class),
                r.get("titular_nombre", String.class),
                r.get("titular_documento", String.class),
                r.get("estado_verificacion", String.class),
                r.get("verificacion_ref", String.class));
    }

    /** {@code true} si se guardo; {@code false} si choco con otra decision de la cuenta, la revision, el jti o la clave. */
    public boolean guardar(DSLContext dsl, Decision d, CuentaPorDecidir sobre) {
        return dsl.insertInto(TABLA)
                        .set(DSL.field("id", UUID.class), d.id())
                        .set(DSL.field("cuenta_destino_id", UUID.class), d.cuentaId())
                        .set(DSL.field("verificada_por", UUID.class), d.verificadaPor())
                        .set(DSL.field("decision", String.class), d.decision())
                        .set(DSL.field("motivo", String.class), d.motivo())
                        .set(DSL.field("jti", UUID.class), d.jti())
                        .set(DSL.field("clave_idempotencia", String.class), d.clave())
                        .set(DSL.field("decidida_en", OffsetDateTime.class), d.decididaEn())
                        .set(DSL.field("bloqueada_hasta", OffsetDateTime.class), d.bloqueadaHasta())
                        .set(DSL.field("revisa_a_id", UUID.class), d.revisaA())
                        // El titular puede corregir la fila de la cuenta: aca queda sobre que se decidio.
                        .set(DSL.field("entidad_decidida", String.class), TextoSinDatosPersonales.de(sobre.entidad()))
                        .set(DSL.field("tipo_decidido", String.class), sobre.tipo())
                        .set(DSL.field("moneda_decidida", String.class), sobre.moneda())
                        .onConflictDoNothing()
                        .execute()
                == 1;
    }

    /**
     * PENDIENTE (o EN_REVISION, P-25b) → la decision, con {@code verificacion_ref} = el id de la decision. VERIFICADA
     * lleva su fecha y el fin del enfriamiento (regla 91.3.3): verificada no cobra hasta que pase. La precondicion va en
     * la escritura (regla 96.3.2): si otro pedido ya cambio el estado, no se aplica.
     */
    public boolean aplicar(DSLContext dsl, Decision d, String estadoAnterior) {
        boolean verificada = "VERIFICADA".equals(d.decision());
        return dsl.update(CUENTA)
                        .set(DSL.field("estado_verificacion", String.class), d.decision())
                        .set(DSL.field("verificacion_ref", String.class), d.id().toString())
                        .set(DSL.field("verificada_en", OffsetDateTime.class), verificada ? d.decididaEn() : null)
                        .set(DSL.field("bloqueada_hasta", OffsetDateTime.class), d.bloqueadaHasta())
                        .where(DSL.field("id", UUID.class).eq(d.cuentaId()))
                        .and(DSL.field("estado_verificacion", String.class).eq(estadoAnterior))
                        .execute()
                == 1;
    }

    /**
     * La fila de {@code comun.bitacora_evento} (R-AUD-02): quien decidio, sobre que cuenta, antes y despues. Sin numero,
     * titular ni documento (regla 90.2.1). La cadena de hash la calcula el disparador de la base (R-AUD-09).
     */
    public void bitacora(DSLContext dsl, Decision d, String estadoAnterior, String rol, UUID correlacion) {
        dsl.insertInto(DSL.table(DSL.name("comun", "bitacora_evento")))
                .set(DSL.field("id", UUID.class), UUID.randomUUID())
                .set(DSL.field("entidad", String.class), "cuenta_bancaria_beneficiario")
                .set(DSL.field("entidad_id", UUID.class), d.cuentaId())
                .set(DSL.field("accion", String.class), "CAMBIO_ESTADO")
                .set(DSL.field("actor_usuario_id", UUID.class), d.verificadaPor())
                .set(DSL.field("actor_rol", String.class), rol)
                .set(DSL.field("origen", String.class), "PANEL_ADMIN")
                .set(DSL.field("correlation_id", UUID.class), correlacion)
                .set(
                        DSL.field("valor_anterior", JSONB.class),
                        JSONB.valueOf("{\"estado_verificacion\":\"" + estadoAnterior + "\"}"))
                .set(
                        DSL.field("valor_nuevo", JSONB.class),
                        JSONB.valueOf("{\"estado_verificacion\":\"" + d.decision() + "\",\"verificacion_ref\":\""
                                + d.id() + "\"}"))
                .set(DSL.field("campos_modificados", String.class), "estado_verificacion,verificacion_ref")
                .set(
                        DSL.field("motivo", String.class),
                        (d.revisaA() == null
                                        ? "P-25 verificacion por operador: "
                                        : "P-25b revision por otro operador: ")
                                + TextoSinDatosPersonales.de(d.motivo()))
                .set(DSL.field("fecha_hora", OffsetDateTime.class), d.decididaEn())
                .execute();
    }

    private static java.util.List<org.jooq.Field<?>> campos() {
        return java.util.List.of(
                DSL.field("id", UUID.class),
                DSL.field("cuenta_destino_id", UUID.class),
                DSL.field("verificada_por", UUID.class),
                DSL.field("decision", String.class),
                DSL.field("motivo", String.class),
                DSL.field("jti", UUID.class),
                DSL.field("clave_idempotencia", String.class),
                DSL.field("decidida_en", OffsetDateTime.class),
                DSL.field("bloqueada_hasta", OffsetDateTime.class),
                DSL.field("revisa_a_id", UUID.class));
    }

    private Decision aDecision(org.jooq.Record r) {
        return new Decision(
                r.get("id", UUID.class),
                r.get("cuenta_destino_id", UUID.class),
                r.get("verificada_por", UUID.class),
                r.get("decision", String.class),
                r.get("motivo", String.class),
                r.get("jti", UUID.class),
                r.get("clave_idempotencia", String.class),
                r.get("decidida_en", OffsetDateTime.class),
                r.get("bloqueada_hasta", OffsetDateTime.class),
                r.get("revisa_a_id", UUID.class));
    }

    public record Decision(
            UUID id,
            UUID cuentaId,
            UUID verificadaPor,
            String decision,
            String motivo,
            UUID jti,
            String clave,
            OffsetDateTime decididaEn,
            OffsetDateTime bloqueadaHasta,
            UUID revisaA) {}
}
