package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * El libro: {@code transaccion_billetera} y sus {@code movimiento_billetera}.
 *
 * <p>**Append-only.** No hay ningun metodo que actualice o borre un movimiento, y no
 * es una omision: R-AUD-01 lo hace cumplir con un trigger, y la unica correccion
 * valida es el movimiento inverso (CU-14). Un {@code UPDATE} sobre el libro seria
 * reescribir el pasado de la plata de alguien.
 *
 * <p>Toda transaccion **cuadra**: la suma de debitos iguala la de creditos y ninguna
 * puede estar vacia (R-BIL-01, trigger diferido al COMMIT). Por eso {@code registrar}
 * recibe las dos patas juntas: no hay forma de escribir media transaccion.
 */
@Component
public class LibroDeBilletera {

    /** Una pata del asiento: de que cuenta sale o a que cuenta entra. */
    public record Pata(UUID cuentaId, String sentido, Dinero monto, String glosa) {

        public static Pata debito(UUID cuentaId, Dinero monto, String glosa) {
            return new Pata(cuentaId, "DEBITO", monto, glosa);
        }

        public static Pata credito(UUID cuentaId, Dinero monto, String glosa) {
            return new Pata(cuentaId, "CREDITO", monto, glosa);
        }
    }

    /**
     * Escribe la transaccion con todas sus patas.
     *
     * <p>{@code hash_registro} encadena el libro: cada fila lleva el hash de la
     * anterior, asi que alterar una del medio rompe la cadena y se nota. Se calcula
     * sobre los datos que no pueden cambiar sin cambiar el hecho.
     */
    public UUID registrar(
            DSLContext dsl,
            String tipo,
            String origenTipo,
            UUID origenId,
            String canal,
            Dinero montoTotal,
            String claveIdempotencia,
            Optional<UUID> iniciadaPor,
            List<Pata> patas,
            OffsetDateTime ahora) {
        // El libro lo escribe el sistema, nunca el titular: las politicas de fila reservan
        // `movimiento_billetera` y los saldos al sistema. El permiso para llegar hasta aca ya
        // lo valido cada caso de uso; el rol de sistema dura solo lo que dura este bloque.
        return registrarVinculada(
                dsl,
                UUID.randomUUID(),
                tipo,
                origenTipo,
                origenId,
                canal,
                montoTotal,
                claveIdempotencia,
                iniciadaPor,
                patas,
                Vinculos.ninguno(),
                ahora);
    }

    /** A que grupo pertenece la transaccion y con que asiento del mayor quedo asentada (ambos opcionales). */
    public record Vinculos(Optional<UUID> grupoId, Optional<UUID> asientoId) {
        public static Vinculos ninguno() {
            return new Vinculos(Optional.empty(), Optional.empty());
        }
    }

    /**
     * Igual que {@link #registrar}, pero con el identificador de la transaccion ya decidido y sus vinculos al grupo y al
     * asiento del mayor. Existe porque el libro es append-only: el asiento ({@code origen_id} = esta transaccion) se
     * escribe PRIMERO y la transaccion nace ya apuntandolo; enlazarlos despues exigiria un UPDATE sobre el libro.
     */
    public UUID registrarVinculada(
            DSLContext dsl,
            UUID id,
            String tipo,
            String origenTipo,
            UUID origenId,
            String canal,
            Dinero montoTotal,
            String claveIdempotencia,
            Optional<UUID> iniciadaPor,
            List<Pata> patas,
            Vinculos vinculos,
            OffsetDateTime ahora) {
        return Datos.comoSistema(
                dsl,
                () -> escribir(
                        dsl,
                        id,
                        tipo,
                        origenTipo,
                        origenId,
                        canal,
                        montoTotal,
                        claveIdempotencia,
                        iniciadaPor,
                        patas,
                        vinculos,
                        ahora));
    }

    private UUID escribir(
            DSLContext dsl,
            UUID id,
            String tipo,
            String origenTipo,
            UUID origenId,
            String canal,
            Dinero montoTotal,
            String claveIdempotencia,
            Optional<UUID> iniciadaPor,
            List<Pata> patas,
            Vinculos vinculos,
            OffsetDateTime ahora) {

        String hashAnterior = ultimoHash(dsl);
        dsl.insertInto(DSL.table(DSL.name("nucleo_financiero", "transaccion_billetera")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("tipo", String.class), tipo)
                .set(DSL.field("estado", String.class), "APLICADA")
                .set(DSL.field("moneda", String.class), montoTotal.moneda().name())
                .set(DSL.field("monto_total", BigDecimal.class), montoTotal.monto())
                .set(DSL.field("grupo_id", UUID.class), vinculos.grupoId().orElse(null))
                .set(
                        DSL.field("asiento_contable_id", UUID.class),
                        vinculos.asientoId().orElse(null))
                .set(DSL.field("origen_tipo", String.class), origenTipo)
                .set(DSL.field("origen_id", UUID.class), origenId)
                .set(DSL.field("canal", String.class), canal)
                .set(DSL.field("iniciada_por", UUID.class), iniciadaPor.orElse(null))
                .set(DSL.field("clave_idempotencia", String.class), claveIdempotencia)
                .set(DSL.field("hash_registro", String.class), hashDe(id, montoTotal, hashAnterior))
                .set(DSL.field("hash_anterior", String.class), hashAnterior)
                .set(DSL.field("ocurrida_en", OffsetDateTime.class), ahora)
                .set(DSL.field("registrada_en", OffsetDateTime.class), ahora)
                .execute();

        var insert = dsl.insertInto(
                DSL.table(DSL.name("nucleo_financiero", "movimiento_billetera")),
                DSL.field("id", UUID.class),
                DSL.field("transaccion_id", UUID.class),
                DSL.field("cuenta_billetera_id", UUID.class),
                DSL.field("orden", Short.class),
                DSL.field("sentido", String.class),
                DSL.field("monto", BigDecimal.class),
                DSL.field("saldo_disponible_posterior", BigDecimal.class),
                DSL.field("saldo_retenido_posterior", BigDecimal.class),
                DSL.field("glosa", String.class),
                DSL.field("registrado_en", OffsetDateTime.class));

        short orden = 1;
        for (Pata pata : patas) {
            insert = insert.values(
                    UUID.randomUUID(),
                    id,
                    pata.cuentaId(),
                    orden++,
                    pata.sentido(),
                    pata.monto().monto(),
                    BigDecimal.ZERO,
                    BigDecimal.ZERO,
                    pata.glosa(),
                    ahora);
        }
        insert.execute();
        return id;
    }

    /**
     * R-BIL-06: la clave se ampara en el titular, nunca sola.
     *
     * <p>El {@code WHERE} replica exactamente el {@code COALESCE} de {@code uq_tx_idem}
     * (`sql/40_reglas/restricciones.sql:236-238`): la clave vive en el espacio de
     * {@code (iniciada_por, origen_tipo)}, con el centinela para las operaciones sin
     * usuario. Buscar solo por {@code clave_idempotencia} —como se hacia antes— hace que
     * dos titulares distintos que coincidan en la clave compartan la misma transaccion:
     * el segundo se queda con la orden del primero en vez de la suya.
     */
    private static final UUID CENTINELA_SIN_USUARIO = UUID.fromString("00000000-0000-0000-0000-000000000000");

    public void bloquearIdempotencia(DSLContext dsl, Optional<UUID> iniciadaPor, String origenTipo, String clave) {
        BloqueoDeIdempotencia.tomar(
                dsl,
                "transaccion_billetera",
                iniciadaPor.orElse(CENTINELA_SIN_USUARIO).toString(),
                origenTipo,
                clave);
    }

    /** Atajo para quien inicia siempre una persona (el titular de la sesion). */
    public Optional<UUID> porClaveIdempotencia(DSLContext dsl, UUID iniciadaPor, String origenTipo, String clave) {
        return porClaveIdempotencia(dsl, Optional.of(iniciadaPor), origenTipo, clave);
    }

    public Optional<UUID> porClaveIdempotencia(
            DSLContext dsl, Optional<UUID> iniciadaPor, String origenTipo, String clave) {
        return Optional.ofNullable(dsl.select(DSL.field("id", UUID.class))
                .from(DSL.table(DSL.name("nucleo_financiero", "transaccion_billetera")))
                .where(DSL.coalesce(DSL.field("iniciada_por", UUID.class), DSL.val(CENTINELA_SIN_USUARIO))
                        .eq(iniciadaPor.orElse(CENTINELA_SIN_USUARIO)))
                .and(DSL.field("origen_tipo", String.class).eq(origenTipo))
                .and(DSL.field("clave_idempotencia").eq(clave))
                .fetchOne(DSL.field("id", UUID.class)));
    }

    /**
     * La transaccion de ESE hecho (la orden, el rescate, la oferta), la haya pedido quien la haya pedido.
     * Es la unicidad por origen de R-BIL-24 vista desde la aplicacion: el segundo pedido con otra clave
     * encuentra el comprobante en vez de chocar con el indice.
     */
    public Optional<UUID> porOrigen(DSLContext dsl, String tipo, UUID origenId) {
        return Datos.comoSistema(
                dsl,
                () -> Optional.ofNullable(dsl.select(DSL.field("id", UUID.class))
                        .from(DSL.table(DSL.name("nucleo_financiero", "transaccion_billetera")))
                        .where(DSL.field("tipo", String.class).eq(tipo))
                        .and(DSL.field("origen_id", UUID.class).eq(origenId))
                        .fetchOne(DSL.field("id", UUID.class))));
    }

    /** El aporte que salio de una billetera: la transaccion, su asiento y las dos cuentas que movio. */
    public record AporteAplicado(UUID transaccionId, UUID asientoId, UUID cuentaDelPagador, UUID cuentaDestino) {}

    /**
     * El aporte cobrado de ESE pago (clave {@code aporte-cobrado:<pagoId>}), sea quien sea el titular: el reembolso lo
     * pide por el pago y no conoce a quien pago. Vacio si el pago no salio de una billetera (u otro canal) o todavia no
     * se consumio el evento del cobro.
     */
    public Optional<AporteAplicado> aporteDelPago(DSLContext dsl, UUID pagoId) {
        return Datos.comoSistema(dsl, () -> {
            var tx = dsl.select(DSL.field("id", UUID.class), DSL.field("asiento_contable_id", UUID.class))
                    .from(DSL.table(DSL.name("nucleo_financiero", "transaccion_billetera")))
                    .where(DSL.field("origen_tipo", String.class).eq("OBLIGACION_APORTE"))
                    .and(DSL.field("clave_idempotencia", String.class).eq("aporte-cobrado:" + pagoId))
                    .fetchOne();
            if (tx == null || tx.get("asiento_contable_id", UUID.class) == null) {
                return Optional.<AporteAplicado>empty();
            }
            UUID id = tx.get("id", UUID.class);
            java.util.function.Function<String, UUID> cuenta = sentido -> dsl.select(DSL.field("cuenta_billetera_id", UUID.class))
                    .from(DSL.table(DSL.name("nucleo_financiero", "movimiento_billetera")))
                    .where(DSL.field("transaccion_id", UUID.class).eq(id))
                    .and(DSL.field("sentido", String.class).eq(sentido))
                    .fetchOne(DSL.field("cuenta_billetera_id", UUID.class));
            return Optional.of(new AporteAplicado(
                    id, tx.get("asiento_contable_id", UUID.class), cuenta.apply("DEBITO"), cuenta.apply("CREDITO")));
        });
    }

    /** Si una pata de esa transaccion toca la cuenta en ese sentido. */
    public boolean tocaLaCuenta(DSLContext dsl, UUID transaccionId, UUID cuentaId, String sentido) {
        return Datos.comoSistema(
                dsl,
                () -> dsl.fetchExists(DSL.selectOne()
                        .from(DSL.table(DSL.name("nucleo_financiero", "movimiento_billetera")))
                        .where(DSL.field("transaccion_id", UUID.class).eq(transaccionId))
                        .and(DSL.field("cuenta_billetera_id", UUID.class).eq(cuentaId))
                        .and(DSL.field("sentido", String.class).eq(sentido))));
    }

    /** Lo que identifica a una transaccion ya escrita: para decidir si un reintento es el mismo hecho. */
    public record Resumen(UUID id, String tipo, UUID origenId, Dinero monto) {}

    public Optional<Resumen> resumen(DSLContext dsl, UUID transaccionId) {
        return Datos.comoSistema(dsl, () -> dsl.select(
                        DSL.field("tipo", String.class),
                        DSL.field("origen_id", UUID.class),
                        DSL.field("monto_total", BigDecimal.class),
                        DSL.field("moneda", String.class))
                .from(DSL.table(DSL.name("nucleo_financiero", "transaccion_billetera")))
                .where(DSL.field("id", UUID.class).eq(transaccionId))
                .fetchOptional(r -> new Resumen(
                        transaccionId,
                        r.get("tipo", String.class),
                        r.get("origen_id", UUID.class),
                        Dinero.de(
                                r.get("monto_total", BigDecimal.class),
                                bo.aportaya.plataforma.dominio.Moneda.valueOf(r.get("moneda", String.class))))));
    }

    private String ultimoHash(DSLContext dsl) {
        return dsl.select(DSL.field("hash_registro", String.class))
                .from(DSL.table(DSL.name("nucleo_financiero", "transaccion_billetera")))
                .orderBy(DSL.field("secuencia").desc())
                .limit(1)
                .fetchOne(DSL.field("hash_registro", String.class));
    }

    private String hashDe(UUID id, Dinero monto, String anterior) {
        String material = id + "|" + monto + "|" + (anterior == null ? "" : anterior);
        try {
            byte[] resumen = java.security.MessageDigest.getInstance("SHA-256")
                    .digest(material.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder texto = new StringBuilder(resumen.length * 2);
            for (byte b : resumen) {
                texto.append(Character.forDigit((b >> 4) & 0xF, 16)).append(Character.forDigit(b & 0xF, 16));
            }
            return texto.toString();
        } catch (java.security.NoSuchAlgorithmException imposible) {
            throw new IllegalStateException("Toda JVM trae SHA-256", imposible);
        }
    }
}
