package bo.aportaya.auditoria.infraestructura;

import bo.aportaya.auditoria.dominio.EnvioFallido;
import bo.aportaya.auditoria.dominio.MotivoDeEnvio;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.Select;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;

/** CU-191 · Los avisos con un envio fallido, de los outbox de todos los servicios, por columnas (nunca el contenido). */
@Repository
public class EnviosFallidosRepositorio {

    /** Los esquemas con outbox. Una prueba lo coteja contra la base: un servicio nuevo no puede quedar afuera. */
    public static final List<String> ESQUEMAS = List.of(
            "aportes",
            "auditoria",
            "conversaciones",
            "cumplimiento",
            "entregas",
            "erp",
            "garantia",
            "grupos",
            "identidad",
            "inversiones",
            "kyc",
            "notificaciones",
            "nucleo_financiero",
            "organizador",
            "publicidad",
            "tarifas",
            "transparencia");

    /** Los mas viejos primero; el par (fecha, id) es la marca de la pagina siguiente. */
    public List<EnvioFallido> pagina(DSLContext dsl, OffsetDateTime despuesDe, UUID despuesDeId, int limite) {
        var fecha = DSL.field("ocurrido_en", OffsetDateTime.class);
        var id = DSL.field("id", UUID.class);
        var desde = despuesDe == null ? DSL.noCondition() : DSL.row(fecha, id).gt(despuesDe, despuesDeId);
        Select<Record> union = null;
        for (String esquema : ESQUEMAS) {
            Select<Record> uno = dsl.select(List.of(
                            DSL.inline(esquema).as("servicio"),
                            id,
                            DSL.field("tipo"),
                            DSL.field("estado"),
                            DSL.field("intentos"),
                            fecha,
                            DSL.field("proximo_intento_en", OffsetDateTime.class),
                            DSL.field("ultimo_error")))
                    .from(DSL.table(DSL.name(esquema, "evento_dominio")))
                    .where(DSL.field("estado").in("PENDIENTE", "TOMADO", "FALLIDO"))
                    .and(DSL.field("ultimo_error").isNotNull())
                    .and(desde);
            union = union == null ? uno : union.unionAll(uno);
        }
        return dsl.select()
                .from(union.asTable("envio"))
                .orderBy(fecha, id)
                .limit(limite)
                .fetch(f -> new EnvioFallido(
                        f.get("servicio", String.class),
                        f.get("id", UUID.class),
                        f.get("tipo", String.class),
                        "FALLIDO".equals(f.get("estado", String.class)),
                        f.get("intentos", Integer.class),
                        f.get("ocurrido_en", OffsetDateTime.class),
                        f.get("proximo_intento_en", OffsetDateTime.class),
                        MotivoDeEnvio.enPalabras(f.get("ultimo_error", String.class))));
    }
}
