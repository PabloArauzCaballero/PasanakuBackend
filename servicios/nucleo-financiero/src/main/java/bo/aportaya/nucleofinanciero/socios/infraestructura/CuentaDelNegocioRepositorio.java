package bo.aportaya.nucleofinanciero.socios.infraestructura;

import bo.aportaya.nucleofinanciero.socios.dominio.CuentaDelNegocio;
import bo.aportaya.plataforma.datos.Datos;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.JSONB;
import org.jooq.Record;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * {@code instrumento_fondeo} del socio (usuario_id NULL, socio_comercial_id del socio). La fila con
 * {@code es_principal} es la cuenta vigente; cambiarla deja la anterior VENCIDO y no principal (no se borra: la orden
 * de retiro vieja la sigue referenciando). Todo con el rol de sistema DESPUES de autorizar: la politica de la tabla es
 * de personas y esta fila no es de ninguna.
 *
 * <p>Brecha B-L2-1: la tabla no tiene {@code registrado_por}. Quien registro queda en {@code respuesta_idempotente}
 * (operacion {@code REGISTRAR_CUENTA_SOCIO}, con el {@code instrumentoId} en el cuerpo) con vigencia hasta despues del
 * enfriamiento; sin ese rastro la verificacion se niega (falla cerrado).
 */
@Component
public class CuentaDelNegocioRepositorio {

    public static final String OPERACION_REGISTRO = "REGISTRAR_CUENTA_SOCIO";
    private static final String ESQUEMA = "nucleo_financiero";
    private static final String TABLA = "instrumento_fondeo";

    /** Serializa los registros de un mismo socio (dos ADMIN cambiando la cuenta a la vez). */
    public void turnarse(DSLContext dsl, UUID socioId) {
        dsl.execute("select pg_advisory_xact_lock(hashtextextended(?, 0))", "cuenta-del-negocio|" + socioId);
    }

    public Optional<CuentaDelNegocio> vigente(DSLContext dsl, UUID socioId) {
        return Datos.comoSistema(dsl, () -> dsl.select()
                .from(DSL.table(DSL.name(ESQUEMA, TABLA)))
                .where(DSL.field("socio_comercial_id", UUID.class).eq(socioId))
                .and(DSL.field("es_principal", Boolean.class).isTrue())
                .fetchOptional(CuentaDelNegocioRepositorio::leer));
    }

    public Optional<CuentaDelNegocio> porId(DSLContext dsl, UUID instrumentoId) {
        return Datos.comoSistema(dsl, () -> dsl.select()
                .from(DSL.table(DSL.name(ESQUEMA, TABLA)))
                .where(DSL.field("id", UUID.class).eq(instrumentoId))
                .and(DSL.field("socio_comercial_id", UUID.class).isNotNull())
                .fetchOptional(CuentaDelNegocioRepositorio::leer));
    }

    /**
     * Registra o renueva la cuenta: PENDIENTE, sin verificar y en enfriamiento hasta {@code bloqueadoHasta}. Si el hash
     * ya existe en OTRO titular devuelve vacio (409 AP-CU11-04, R-BIL-35): lo decide el indice unico
     * {@code uq_instrumento_fondeo_usuario_id_hash_identificador} con ON CONFLICT, no un SELECT previo.
     */
    @SuppressWarnings("checkstyle:ParameterNumber")
    public Optional<UUID> registrar(
            DSLContext dsl,
            UUID socioId,
            String entidad,
            String hash,
            String enmascarado,
            String titularNombre,
            String titularDocumento,
            OffsetDateTime bloqueadoHasta) {
        return Datos.comoSistema(dsl, () -> {
            UUID nuevo = UUID.randomUUID();
            var insertada = dsl.fetchOptional(
                    """
                    INSERT INTO nucleo_financiero.instrumento_fondeo
                        (id, usuario_id, socio_comercial_id, tipo, entidad_financiera, hash_identificador, enmascarado,
                         titular_nombre, titular_documento, titular_coincide, moneda, es_principal,
                         estado_verificacion, bloqueado_hasta)
                    VALUES (?, NULL, ?, 'CUENTA_BANCARIA', ?, ?, ?, ?, ?, true, 'BOB', false, 'PENDIENTE',
                            CAST(? AS timestamptz))
                    ON CONFLICT (usuario_id, hash_identificador) DO NOTHING
                    RETURNING id
                    """,
                    nuevo,
                    socioId,
                    entidad,
                    hash,
                    enmascarado,
                    titularNombre,
                    titularDocumento,
                    bloqueadoHasta);
            UUID id;
            if (insertada.isPresent()) {
                id = nuevo;
            } else {
                var existente = dsl.fetchOne(
                        """
                        SELECT id, socio_comercial_id FROM nucleo_financiero.instrumento_fondeo
                        WHERE usuario_id IS NULL AND hash_identificador = ? FOR UPDATE
                        """,
                        hash);
                if (existente == null || !socioId.equals(existente.get(1, UUID.class))) {
                    return Optional.<UUID>empty();
                }
                id = existente.get(0, UUID.class);
                // La misma cuenta del mismo socio, registrada otra vez: vuelve a PENDIENTE y a enfriamiento.
                dsl.execute(
                        """
                        UPDATE nucleo_financiero.instrumento_fondeo
                           SET entidad_financiera = ?, titular_nombre = ?, titular_documento = ?, titular_coincide = true,
                               estado_verificacion = 'PENDIENTE', metodo_verificacion = NULL, verificado_en = NULL,
                               bloqueado_hasta = CAST(? AS timestamptz)
                         WHERE id = ?
                        """,
                        entidad,
                        titularNombre,
                        titularDocumento,
                        bloqueadoHasta,
                        id);
            }
            dsl.execute(
                    """
                    UPDATE nucleo_financiero.instrumento_fondeo
                       SET es_principal = false,
                           estado_verificacion = CASE WHEN estado_verificacion = 'RECHAZADO' THEN 'RECHAZADO'
                                                      ELSE 'VENCIDO' END
                     WHERE socio_comercial_id = ? AND es_principal AND id <> ?
                    """,
                    socioId,
                    id);
            dsl.execute("UPDATE nucleo_financiero.instrumento_fondeo SET es_principal = true WHERE id = ?", id);
            return Optional.of(id);
        });
    }

    /** VERIFICADO o RECHAZADO solo desde PENDIENTE (precondicion en la escritura). No toca {@code bloqueado_hasta}. */
    public boolean decidir(DSLContext dsl, UUID instrumentoId, boolean verificar, OffsetDateTime ahora) {
        return Datos.comoSistema(
                dsl,
                () -> dsl.execute(
                                """
                        UPDATE nucleo_financiero.instrumento_fondeo
                           SET estado_verificacion = ?, metodo_verificacion = 'OPERADOR',
                               verificado_en = CAST(? AS timestamptz)
                         WHERE id = ? AND socio_comercial_id IS NOT NULL AND estado_verificacion = 'PENDIENTE'
                        """,
                                verificar ? "VERIFICADO" : "RECHAZADO",
                                verificar ? ahora : null,
                                instrumentoId)
                        == 1);
    }

    /** El rastro de quien registro (B-L2-1), vigente hasta {@code expira}. Es tambien la respuesta idempotente. */
    @SuppressWarnings("checkstyle:ParameterNumber")
    public void anotarRegistro(
            DSLContext dsl,
            UUID registradoPor,
            String clave,
            String huella,
            UUID instrumentoId,
            OffsetDateTime ahora,
            OffsetDateTime expira) {
        Datos.comoSistema(dsl, () -> dsl.insertInto(DSL.table(DSL.name(ESQUEMA, "respuesta_idempotente")))
                .set(DSL.field("id", UUID.class), UUID.randomUUID())
                .set(DSL.field("usuario_id", UUID.class), registradoPor)
                .set(DSL.field("operacion", String.class), OPERACION_REGISTRO)
                .set(DSL.field("clave_idempotencia", String.class), clave)
                .set(DSL.field("hash_solicitud", String.class), huella)
                .set(DSL.field("codigo_http", Short.class), (short) 200)
                .set(
                        DSL.field("cuerpo_respuesta", JSONB.class),
                        JSONB.valueOf("{\"instrumentoId\":\"" + instrumentoId + "\"}"))
                .set(DSL.field("registrada_en", OffsetDateTime.class), ahora)
                .set(DSL.field("expira_en", OffsetDateTime.class), expira)
                .execute());
    }

    /** Quien registro por ultima vez esa cuenta, si el rastro existe. */
    public Optional<UUID> registradoPor(DSLContext dsl, UUID instrumentoId) {
        return Datos.comoSistema(dsl, () -> dsl.fetchOptional(
                        """
                        SELECT usuario_id FROM nucleo_financiero.respuesta_idempotente
                         WHERE operacion = ? AND cuerpo_respuesta ->> 'instrumentoId' = ?
                         ORDER BY registrada_en DESC, id DESC LIMIT 1
                        """,
                        OPERACION_REGISTRO,
                        instrumentoId.toString())
                .map(f -> f.get(0, UUID.class)));
    }

    private static CuentaDelNegocio leer(Record f) {
        return new CuentaDelNegocio(
                f.get("id", UUID.class),
                f.get("socio_comercial_id", UUID.class),
                f.get("entidad_financiera", String.class),
                f.get("enmascarado", String.class),
                f.get("titular_nombre", String.class),
                Boolean.TRUE.equals(f.get("titular_coincide", Boolean.class)),
                f.get("moneda", String.class),
                f.get("estado_verificacion", String.class),
                Optional.ofNullable(f.get("bloqueado_hasta", OffsetDateTime.class)),
                Optional.ofNullable(f.get("verificado_en", OffsetDateTime.class)));
    }
}
