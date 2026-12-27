package bo.aportaya.entregas.infraestructura;

import bo.aportaya.entregas.infraestructura.CuentaDestinoRepositorio.Cuenta;
import bo.aportaya.plataforma.dominio.TextoSinDatosPersonales;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.JSONB;
import org.jooq.Record1;
import org.jooq.SelectConditionStep;
import org.jooq.impl.DSL;

/** P-25b · el titular vuelve a registrar una cuenta RECHAZADA, igual o con los datos corregidos, y otro operador la revisa. */
public final class PedidoDeRevision {

    private PedidoDeRevision() {}

    /**
     * RECHAZADA → EN_REVISION, con los datos de {@code pedida}. Si no hay decision de un operador que revisar (la rechazo el
     * verificador de prueba, o es anterior a guardarla), vuelve a PENDIENTE sin referencia y se verifica como la primera vez.
     *
     * <p>Si tiene decisiones pero la referencia no es ninguna RECHAZADA suya, no cambia: nadie podria decidirla, ni como primera vez
     * ni como revision. La cuenta {@code despliegue/diagnosticos/cuentas_rechazadas_sin_decision.sql} ({@code decidible = f}).
     *
     * <p>La precondicion va en la escritura: una PENDIENTE, EN_REVISION o VERIFICADA no cambia, y devuelve vacio. El numero, el
     * titular, si es la principal y el enfriamiento no se tocan; la decision RECHAZADA queda en {@code verificacion_ref} y en su fila
     * append-only. Espera en la cola desde {@code ahora}: el pedido, no el registro.
     */
    public static Optional<String> aplicar(DSLContext dsl, UUID cuentaId, Datos pedida, OffsetDateTime ahora) {
        var revisable = DSL.exists(decisionesDe(cuentaId)
                .and(DSL.field("d.decision", String.class).eq("RECHAZADA"))
                .and(DSL.field("d.id").cast(String.class).eq(DSL.field("c.verificacion_ref", String.class))));
        return dsl.update(DSL.table(DSL.name("entregas", "cuenta_bancaria_beneficiario"))
                        .as("c"))
                .set(
                        DSL.field("estado_verificacion", String.class),
                        siRevisable(revisable, DSL.val("EN_REVISION"), "PENDIENTE"))
                .set(
                        DSL.field("verificacion_ref", String.class),
                        siRevisable(revisable, DSL.field("c.verificacion_ref", String.class), null))
                .set(
                        DSL.field("metodo_verificacion", String.class),
                        siRevisable(revisable, DSL.field("c.metodo_verificacion", String.class), null))
                .set(DSL.field("entidad_financiera", String.class), pedida.entidad())
                .set(DSL.field("tipo_cuenta", String.class), pedida.tipo())
                .set(DSL.field("moneda", String.class), pedida.moneda())
                .set(DSL.field("en_espera_desde", OffsetDateTime.class), ahora)
                .where(DSL.field("c.id", UUID.class).eq(cuentaId))
                .and(DSL.field("c.estado_verificacion", String.class).eq("RECHAZADA"))
                .and(revisable.or(DSL.notExists(decisionesDe(cuentaId))))
                .returningResult(DSL.field("c.estado_verificacion", String.class))
                .fetchOptional(r -> r.value1());
    }

    private static SelectConditionStep<Record1<Integer>> decisionesDe(UUID cuentaId) {
        return DSL.selectOne()
                .from(DSL.table(DSL.name("entregas", "verificacion_cuenta_destino"))
                        .as("d"))
                .where(DSL.field("d.cuenta_destino_id", UUID.class).eq(cuentaId));
    }

    private static Field<String> siRevisable(Condition revisable, Field<String> si, String no) {
        return DSL.when(revisable, si).otherwise(DSL.val(no, String.class));
    }

    /**
     * Quien lo pidio, sobre que cuenta, antes y despues. Si corrigio los datos, tambien cuales eran: la fila ya no los tiene. Sin
     * numero, titular ni documento (regla 90.2.1); el banco lo escribe la persona, asi que se tapa lo que parezca un dato suyo.
     */
    public static void bitacora(
            DSLContext dsl,
            Cuenta previa,
            Datos pedida,
            String estado,
            String rol,
            UUID correlacion,
            OffsetDateTime cuando) {
        boolean corrige = !Datos.de(previa).equals(pedida);
        dsl.insertInto(DSL.table(DSL.name("comun", "bitacora_evento")))
                .set(DSL.field("id", UUID.class), UUID.randomUUID())
                .set(DSL.field("entidad", String.class), "cuenta_bancaria_beneficiario")
                .set(DSL.field("entidad_id", UUID.class), previa.id())
                .set(DSL.field("accion", String.class), "CAMBIO_ESTADO")
                .set(DSL.field("actor_usuario_id", UUID.class), previa.usuarioId())
                .set(DSL.field("actor_rol", String.class), rol)
                .set(DSL.field("origen", String.class), "API_PUBLICA")
                .set(DSL.field("correlation_id", UUID.class), correlacion)
                .set(DSL.field("valor_anterior", JSONB.class), valor("RECHAZADA", Datos.de(previa), corrige))
                .set(DSL.field("valor_nuevo", JSONB.class), valor(estado, pedida, corrige))
                .set(
                        DSL.field("campos_modificados", String.class),
                        "estado_verificacion" + (corrige ? ",entidad_financiera,tipo_cuenta,moneda" : ""))
                .set(
                        DSL.field("motivo", String.class),
                        "P-25b el titular pidio revision de la cuenta rechazada" + (corrige ? " con otros datos" : ""))
                .set(DSL.field("fecha_hora", OffsetDateTime.class), cuando)
                .execute();
    }

    private static Field<JSONB> valor(String estado, Datos d, boolean corrige) {
        var clave = DSL.key("estado_verificacion").value(estado);
        return corrige
                ? DSL.jsonbObject(
                        clave,
                        DSL.key("entidad_financiera").value(TextoSinDatosPersonales.de(d.entidad())),
                        DSL.key("tipo_cuenta").value(d.tipo()),
                        DSL.key("moneda").value(d.moneda()))
                : DSL.jsonbObject(clave);
    }

    /** Lo que se puede corregir de una cuenta rechazada. */
    public record Datos(String entidad, String tipo, String moneda) {

        public static Datos de(Cuenta c) {
            return new Datos(c.entidad(), c.tipo(), c.moneda());
        }
    }
}
