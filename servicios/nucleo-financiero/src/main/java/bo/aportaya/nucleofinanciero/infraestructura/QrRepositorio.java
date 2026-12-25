package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * {@code qr_transferencia}: el cobro que una billetera publica con un QR interno.
 *
 * <p>La fila es la verdad: el contenido del QR solo lleva el identificador y una firma. Importe,
 * vencimiento y estado viven aca, de modo que alterar el QR no puede cambiar a quien se paga ni
 * cuanto. El estado cambia con un UPDATE condicionado a que siga vigente: la carrera la decide la
 * base, no un {@code if}.
 *
 * <p><b>Todo corre con el rol de sistema.</b> La politica de fila de esta tabla no deja pasar a ninguna persona: quien paga
 * no es el dueno del cobro, y abrirla al titular tampoco alcanzaria. Quien llama ya comprobo de quien es la billetera (al
 * emitir) o tiene el contenido firmado (al leer y pagar), que es lo que autoriza a ver ESE cobro.
 */
@Component
public class QrRepositorio {

    public UUID crear(
            DSLContext dsl,
            UUID cuentaId,
            String modalidad,
            Optional<Dinero> monto,
            Moneda moneda,
            Optional<String> concepto,
            Optional<OffsetDateTime> expiraEn,
            OffsetDateTime ahora) {
        UUID id = UUID.randomUUID();
        Datos.comoSistema(dsl, () -> dsl.insertInto(DSL.table(DSL.name("nucleo_financiero", "qr_transferencia")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("cuenta_billetera_id", UUID.class), cuentaId)
                .set(DSL.field("modalidad", String.class), modalidad)
                .set(
                        DSL.field("monto", BigDecimal.class),
                        monto.map(Dinero::monto).orElse(null))
                .set(DSL.field("moneda", String.class), moneda.name())
                .set(DSL.field("concepto", String.class), concepto.orElse(null))
                .set(DSL.field("estado", String.class), "VIGENTE")
                .set(DSL.field("expira_en", OffsetDateTime.class), expiraEn.orElse(null))
                .set(DSL.field("creado_en", OffsetDateTime.class), ahora)
                .execute());
        return id;
    }

    /** El QR bloqueado: dos pagos del mismo QR dinamico se turnan y el segundo lo encuentra usado. */
    public Optional<Qr> bloquear(DSLContext dsl, UUID qrId) {
        return consultar(dsl, qrId, true);
    }

    /** Lectura sin bloqueo, para mostrarle a quien va a pagar a quien y cuanto. */
    public Optional<Qr> ver(DSLContext dsl, UUID qrId) {
        return consultar(dsl, qrId, false);
    }

    private Optional<Qr> consultar(DSLContext dsl, UUID qrId, boolean bloquear) {
        var consulta = dsl.select(
                        DSL.field("id", UUID.class),
                        DSL.field("cuenta_billetera_id", UUID.class),
                        DSL.field("modalidad", String.class),
                        DSL.field("monto", BigDecimal.class),
                        DSL.field("moneda", String.class),
                        DSL.field("concepto", String.class),
                        DSL.field("estado", String.class),
                        DSL.field("expira_en", OffsetDateTime.class),
                        DSL.field("transaccion_id", UUID.class))
                .from(DSL.table(DSL.name("nucleo_financiero", "qr_transferencia")))
                .where(DSL.field("id", UUID.class).eq(qrId));
        Record fila =
                Datos.comoSistema(dsl, () -> bloquear ? consulta.forUpdate().fetchOne() : consulta.fetchOne());
        return Optional.ofNullable(fila).map(QrRepositorio::mapear);
    }

    private static Qr mapear(Record f) {
        Moneda moneda = Moneda.valueOf(f.get("moneda", String.class));
        BigDecimal monto = f.get("monto", BigDecimal.class);
        return new Qr(
                f.get("id", UUID.class),
                f.get("cuenta_billetera_id", UUID.class),
                f.get("modalidad", String.class),
                Optional.ofNullable(monto).map(m -> Dinero.de(m, moneda)),
                moneda,
                Optional.ofNullable(f.get("concepto", String.class)),
                f.get("estado", String.class),
                Optional.ofNullable(f.get("expira_en", OffsetDateTime.class))
                        .map(t -> t.withOffsetSameInstant(java.time.ZoneOffset.UTC)),
                Optional.ofNullable(f.get("transaccion_id", UUID.class)));
    }

    /** Consume el QR dinamico, solo si sigue vigente. */
    public boolean usar(DSLContext dsl, UUID qrId, UUID transaccionId, OffsetDateTime ahora) {
        return Datos.comoSistema(dsl, () -> dsl.update(DSL.table(DSL.name("nucleo_financiero", "qr_transferencia")))
                        .set(DSL.field("estado", String.class), "USADO")
                        .set(DSL.field("transaccion_id", UUID.class), transaccionId)
                        .set(DSL.field("usado_en", OffsetDateTime.class), ahora)
                        .where(DSL.field("id", UUID.class).eq(qrId))
                        .and(DSL.field("estado").eq("VIGENTE"))
                        .and(DSL.field("modalidad").eq("DINAMICO"))
                        .execute())
                > 0;
    }

    /** El numero de cuenta enmascarado: lo unico de la cuenta destino que ve quien paga. */
    public Optional<String> numeroDeCuenta(DSLContext dsl, UUID cuentaId) {
        return Datos.comoSistema(
                dsl,
                () -> Optional.ofNullable(dsl.select(DSL.field("numero_cuenta", String.class))
                        .from(DSL.table(DSL.name("nucleo_financiero", "cuenta_billetera")))
                        .where(DSL.field("id", UUID.class).eq(cuentaId))
                        .fetchOne(DSL.field("numero_cuenta", String.class))));
    }

    /** Si la cuenta es de un grupo: su pozo o su fondo. Una transferencia no va ahi (AP-CU12-24). */
    public boolean esDeGrupo(DSLContext dsl, UUID cuentaId) {
        return Datos.comoSistema(
                dsl,
                () -> dsl.fetchExists(DSL.selectOne()
                        .from(DSL.table(DSL.name("nucleo_financiero", "cuenta_billetera")))
                        .where(DSL.field("id", UUID.class).eq(cuentaId))
                        .and(DSL.field("grupo_id").isNotNull())));
    }

    /** El negocio duenio de la cuenta que cobra, o vacio si es la billetera de una persona. */
    public Optional<UUID> negocioDe(DSLContext dsl, UUID cuentaId) {
        return Datos.comoSistema(
                dsl,
                () -> Optional.ofNullable(dsl.select(DSL.field("socio_comercial_id", UUID.class))
                        .from(DSL.table(DSL.name("nucleo_financiero", "cuenta_billetera")))
                        .where(DSL.field("id", UUID.class).eq(cuentaId))
                        .and(DSL.field("tipo", String.class).eq("SOCIO_COMERCIAL"))
                        .fetchOne(DSL.field("socio_comercial_id", UUID.class))));
    }

    public record Qr(
            UUID id,
            UUID cuentaId,
            String modalidad,
            Optional<Dinero> monto,
            Moneda moneda,
            Optional<String> concepto,
            String estado,
            Optional<OffsetDateTime> expiraEn,
            Optional<UUID> transaccionId) {

        public boolean esDinamico() {
            return "DINAMICO".equals(modalidad);
        }
    }
    /** Cuando ocurrio el pago, segun el libro: el reintento muestra la hora del original. */
    public OffsetDateTime pagadoEn(DSLContext dsl, UUID transaccionId) {
        return Datos.comoSistema(dsl, () -> dsl.select(DSL.field("ocurrida_en", OffsetDateTime.class))
                .from(DSL.table(DSL.name("nucleo_financiero", "transaccion_billetera")))
                .where(DSL.field("id", UUID.class).eq(transaccionId))
                .fetchSingle()
                .value1());
    }
}
