package bo.aportaya.entregas.infraestructura;

import bo.aportaya.entregas.dominio.CuentaEnmascarada;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.JSONB;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * {@code cuenta_bancaria_beneficiario}.
 *
 * <p>El numero completo **no se guarda ni se selecciona nunca**: lo que sale de aca es
 * el hash, el enmascarado y el estado. Si una consulta devolviera el numero en claro,
 * terminaria en un log o en una respuesta HTTP sin que nadie lo decidiera.
 */
@Component
public class CuentaDestinoRepositorio {

    public Optional<Cuenta> ver(DSLContext dsl, UUID id) {
        return dsl.select(campos())
                .from(DSL.table(DSL.name("entregas", "cuenta_bancaria_beneficiario")))
                .where(DSL.field("id", UUID.class).eq(id))
                .fetchOptional(this::aCuenta);
    }

    /** Los registros de una persona van de a uno: el segundo de la misma cuenta la encuentra hecha en vez de chocar con el indice. */
    public void turnarRegistros(DSLContext dsl, UUID usuarioId) {
        dsl.execute("select pg_advisory_xact_lock(hashtextextended(?, 0))", "registro-de-cuenta-destino:" + usuarioId);
    }

    /** La misma cuenta del mismo usuario, si ya la registro (uq_cuenta_benef_hash). */
    public Optional<Cuenta> porHash(DSLContext dsl, UUID usuarioId, String hash) {
        return dsl.select(campos())
                .from(DSL.table(DSL.name("entregas", "cuenta_bancaria_beneficiario")))
                .where(DSL.field("usuario_id", UUID.class)
                        .eq(usuarioId)
                        .and(DSL.field("hash_numero_cuenta", String.class).eq(hash)))
                .fetchOptional(this::aCuenta);
    }

    /**
     * H3.S2.M1 · la cuenta VERIFICADA del beneficiario a la que el sistema le ordena el pago, en la moneda de la
     * entrega y FUERA de su enfriamiento (regla 91.3.3): la principal primero, despues la mas recientemente verificada.
     * Vacio si no tiene ninguna apta: la orden espera y no se autoriza nada. (Quien emite la vuelve a comprobar.)
     */
    public Optional<Cuenta> aptaDe(DSLContext dsl, UUID usuarioId, String moneda, OffsetDateTime ahora) {
        var bloqueada = DSL.field("bloqueada_hasta", OffsetDateTime.class);
        return dsl.select(campos())
                .from(DSL.table(DSL.name("entregas", "cuenta_bancaria_beneficiario")))
                .where(DSL.field("usuario_id", UUID.class)
                        .eq(usuarioId)
                        .and(DSL.field("estado_verificacion", String.class).eq("VERIFICADA"))
                        .and(DSL.field("moneda", String.class).eq(moneda))
                        .and(bloqueada.isNull().or(bloqueada.le(ahora))))
                .orderBy(
                        DSL.field("es_principal", Boolean.class).desc(),
                        DSL.field("verificada_en", OffsetDateTime.class).desc().nullsLast(),
                        DSL.field("id", UUID.class))
                .limit(1)
                .fetchOptional(this::aCuenta);
    }

    public int cuantasTiene(DSLContext dsl, UUID usuarioId) {
        return dsl.fetchCount(
                DSL.table(DSL.name("entregas", "cuenta_bancaria_beneficiario")),
                DSL.field("usuario_id", UUID.class).eq(usuarioId));
    }

    public UUID registrar(
            DSLContext dsl,
            UUID usuarioId,
            String tipoCuenta,
            String entidad,
            String numeroCifrado,
            CuentaEnmascarada enmascarada,
            String titularNombre,
            String titularDocumento,
            String moneda,
            boolean esPrincipal,
            OffsetDateTime ahora) {

        UUID id = UUID.randomUUID();
        dsl.insertInto(DSL.table(DSL.name("entregas", "cuenta_bancaria_beneficiario")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("usuario_id", UUID.class), usuarioId)
                .set(DSL.field("tipo_cuenta", String.class), tipoCuenta)
                .set(DSL.field("entidad_financiera", String.class), entidad)
                .set(DSL.field("numero_cuenta_cifrado", String.class), numeroCifrado)
                .set(DSL.field("version_llave", Short.class), (short) enmascarada.versionLlave())
                .set(DSL.field("hash_numero_cuenta", String.class), enmascarada.hash())
                .set(DSL.field("numero_enmascarado", String.class), enmascarada.enmascarado())
                .set(DSL.field("titular_nombre", String.class), titularNombre)
                .set(DSL.field("titular_documento", String.class), titularDocumento)
                .set(DSL.field("moneda", String.class), moneda)
                .set(DSL.field("es_principal", Boolean.class), esPrincipal)
                .set(DSL.field("estado_verificacion", String.class), "PENDIENTE")
                .set(DSL.field("en_espera_desde", OffsetDateTime.class), ahora)
                .execute();
        return id;
    }

    /**
     * R10-02 · registra el PEDIDO del titular (el metodo) sobre una cuenta PENDIENTE sin pedido previo. No toca el
     * estado: VERIFICADA no se escribe desde aca. {@code true} si el pedido es nuevo.
     */
    public boolean pedirVerificacion(DSLContext dsl, UUID id, String metodo) {
        return dsl.update(DSL.table(DSL.name("entregas", "cuenta_bancaria_beneficiario")))
                        .set(DSL.field("metodo_verificacion", String.class), metodo)
                        .where(DSL.field("id", UUID.class)
                                .eq(id)
                                .and(DSL.field("estado_verificacion", String.class)
                                        .eq("PENDIENTE"))
                                .and(DSL.field("metodo_verificacion", String.class)
                                        .isNull()))
                        .execute()
                == 1;
    }

    /**
     * P-25b · RECHAZADA → EN_REVISION: el titular re-registro la misma cuenta y pide que otro operador la revise. Solo
     * cambia el estado y desde cuando espera: la decision RECHAZADA queda en {@code verificacion_ref} y en su fila append-only.
     */
    public boolean pedirRevision(DSLContext dsl, UUID cuentaId, OffsetDateTime ahora) {
        return dsl.update(DSL.table(DSL.name("entregas", "cuenta_bancaria_beneficiario")))
                        .set(DSL.field("estado_verificacion", String.class), "EN_REVISION")
                        .set(DSL.field("en_espera_desde", OffsetDateTime.class), ahora)
                        .where(DSL.field("id", UUID.class).eq(cuentaId))
                        .and(DSL.field("estado_verificacion", String.class).eq("RECHAZADA"))
                        .execute()
                == 1;
    }

    /** P-25b · la fila de bitacora del pedido de revision: quien (el titular), sobre que cuenta, antes y despues. */
    public void bitacoraRevisionPedida(
            DSLContext dsl, UUID cuentaId, UUID titular, String rol, UUID correlacion, OffsetDateTime cuando) {
        dsl.insertInto(DSL.table(DSL.name("comun", "bitacora_evento")))
                .set(DSL.field("id", UUID.class), UUID.randomUUID())
                .set(DSL.field("entidad", String.class), "cuenta_bancaria_beneficiario")
                .set(DSL.field("entidad_id", UUID.class), cuentaId)
                .set(DSL.field("accion", String.class), "CAMBIO_ESTADO")
                .set(DSL.field("actor_usuario_id", UUID.class), titular)
                .set(DSL.field("actor_rol", String.class), rol)
                .set(DSL.field("origen", String.class), "API_PUBLICA")
                .set(DSL.field("correlation_id", UUID.class), correlacion)
                .set(DSL.field("valor_anterior", JSONB.class), JSONB.valueOf("{\"estado_verificacion\":\"RECHAZADA\"}"))
                .set(DSL.field("valor_nuevo", JSONB.class), JSONB.valueOf("{\"estado_verificacion\":\"EN_REVISION\"}"))
                .set(DSL.field("campos_modificados", String.class), "estado_verificacion")
                .set(DSL.field("motivo", String.class), "P-25b el titular pidio revision de la cuenta rechazada")
                .set(DSL.field("fecha_hora", OffsetDateTime.class), cuando)
                .execute();
    }

    /**
     * CORR-A H2 · la decision del verificador de PRUEBA. La precondicion va en la escritura (regla 96.3.2): solo una
     * cuenta PENDIENTE; dos pedidos a la vez dejan pasar uno. {@code verificacion_ref} lleva el prefijo {@code PRUEBA:}
     * para que nadie la confunda con la decision de un operador (que es una fila de {@code verificacion_cuenta_destino}).
     */
    public boolean decidirDePrueba(
            DSLContext dsl, UUID id, String decision, OffsetDateTime ahora, OffsetDateTime bloqueadaHasta) {
        boolean verificada = "VERIFICADA".equals(decision);
        return dsl.update(DSL.table(DSL.name("entregas", "cuenta_bancaria_beneficiario")))
                        .set(DSL.field("estado_verificacion", String.class), decision)
                        .set(DSL.field("metodo_verificacion", String.class), "PRUEBA")
                        .set(DSL.field("verificacion_ref", String.class), "PRUEBA:" + UUID.randomUUID())
                        .set(DSL.field("verificada_en", OffsetDateTime.class), verificada ? ahora : null)
                        .set(DSL.field("bloqueada_hasta", OffsetDateTime.class), verificada ? bloqueadaHasta : null)
                        .where(DSL.field("id", UUID.class).eq(id))
                        .and(DSL.field("estado_verificacion", String.class).eq("PENDIENTE"))
                        .execute()
                == 1;
    }

    /** CORR-A H2 · la fila de bitacora de la validacion simulada: quien la pidio, sobre que cuenta, antes y despues. */
    public void bitacoraDePrueba(
            DSLContext dsl,
            UUID cuentaId,
            UUID titular,
            String rol,
            String decision,
            UUID correlacion,
            OffsetDateTime cuando) {
        dsl.insertInto(DSL.table(DSL.name("comun", "bitacora_evento")))
                .set(DSL.field("id", UUID.class), UUID.randomUUID())
                .set(DSL.field("entidad", String.class), "cuenta_bancaria_beneficiario")
                .set(DSL.field("entidad_id", UUID.class), cuentaId)
                .set(DSL.field("accion", String.class), "CAMBIO_ESTADO")
                .set(DSL.field("actor_usuario_id", UUID.class), titular)
                .set(DSL.field("actor_rol", String.class), rol)
                .set(DSL.field("origen", String.class), "API_PUBLICA")
                .set(DSL.field("correlation_id", UUID.class), correlacion)
                .set(DSL.field("valor_anterior", JSONB.class), JSONB.valueOf("{\"estado_verificacion\":\"PENDIENTE\"}"))
                .set(
                        DSL.field("valor_nuevo", JSONB.class),
                        JSONB.valueOf("{\"estado_verificacion\":\"" + decision + "\"}"))
                .set(DSL.field("campos_modificados", String.class), "estado_verificacion")
                .set(DSL.field("motivo", String.class), "CORR-A validacion SIMULADA de un ambiente de prueba")
                .set(DSL.field("fecha_hora", OffsetDateTime.class), cuando)
                .execute();
    }

    /** REV-A R-A-10 · bloquea las cuentas del titular, en orden estable, hasta el fin de la transaccion. */
    public void bloquearDelTitular(DSLContext dsl, UUID usuarioId) {
        dsl.select(DSL.field("id", UUID.class))
                .from(DSL.table(DSL.name("entregas", "cuenta_bancaria_beneficiario")))
                .where(DSL.field("usuario_id", UUID.class).eq(usuarioId))
                .orderBy(DSL.field("id"))
                .forUpdate()
                .fetch();
    }

    public Optional<UUID> principalDe(DSLContext dsl, UUID usuarioId) {
        return dsl.select(DSL.field("id", UUID.class))
                .from(DSL.table(DSL.name("entregas", "cuenta_bancaria_beneficiario")))
                .where(DSL.field("usuario_id", UUID.class).eq(usuarioId))
                .and(DSL.field("es_principal", Boolean.class).isTrue())
                .fetchOptional(DSL.field("id", UUID.class));
    }

    /** Baja la principal anterior. Una sola por usuario (uq_cuenta_benef_principal). */
    public void quitarPrincipal(DSLContext dsl, UUID usuarioId) {
        dsl.update(DSL.table(DSL.name("entregas", "cuenta_bancaria_beneficiario")))
                .set(DSL.field("es_principal", Boolean.class), false)
                .where(DSL.field("usuario_id", UUID.class)
                        .eq(usuarioId)
                        .and(DSL.field("es_principal", Boolean.class).isTrue()))
                .execute();
    }

    public boolean designarPrincipal(DSLContext dsl, UUID id) {
        return dsl.update(DSL.table(DSL.name("entregas", "cuenta_bancaria_beneficiario")))
                        .set(DSL.field("es_principal", Boolean.class), true)
                        .where(DSL.field("id", UUID.class).eq(id))
                        .execute()
                == 1;
    }

    private java.util.List<org.jooq.Field<?>> campos() {
        return java.util.List.of(
                DSL.field("id", UUID.class),
                DSL.field("usuario_id", UUID.class),
                DSL.field("hash_numero_cuenta", String.class),
                DSL.field("numero_enmascarado", String.class),
                DSL.field("titular_nombre", String.class),
                DSL.field("titular_documento", String.class),
                DSL.field("moneda", String.class),
                DSL.field("es_principal", Boolean.class),
                DSL.field("estado_verificacion", String.class),
                DSL.field("verificada_en", OffsetDateTime.class),
                DSL.field("bloqueada_hasta", OffsetDateTime.class),
                DSL.field("entidad_financiera", String.class),
                DSL.field("tipo_cuenta", String.class));
    }

    private Cuenta aCuenta(org.jooq.Record f) {
        return new Cuenta(
                f.get("id", UUID.class),
                f.get("usuario_id", UUID.class),
                f.get("hash_numero_cuenta", String.class),
                f.get("numero_enmascarado", String.class),
                f.get("titular_nombre", String.class),
                f.get("titular_documento", String.class),
                f.get("moneda", String.class),
                f.get("es_principal", Boolean.class),
                f.get("estado_verificacion", String.class),
                f.get("verificada_en", OffsetDateTime.class),
                f.get("bloqueada_hasta", OffsetDateTime.class),
                f.get("entidad_financiera", String.class),
                f.get("tipo_cuenta", String.class));
    }

    public record Cuenta(
            UUID id,
            UUID usuarioId,
            String hash,
            String enmascarado,
            String titularNombre,
            String titularDocumento,
            String moneda,
            boolean esPrincipal,
            String estadoVerificacion,
            OffsetDateTime verificadaEn,
            OffsetDateTime bloqueadaHasta,
            String entidad,
            String tipo) {

        public boolean estaVerificada() {
            return "VERIFICADA".equals(estadoVerificacion);
        }
    }
}
