package bo.aportaya.garantia.infraestructura;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.Table;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * Las restricciones que Cobranza ve y levanta: las vigentes nacidas de un expediente por atraso o falta de pago, de
 * otra persona. La misma condicion vale para listar y para escribir: lo que no entra en ella responde igual que lo que
 * no existe.
 */
@Component
public class RestriccionesDeCobranza {

    private static final Table<?> LISTA = DSL.table(DSL.name("garantia", "lista_restriccion_interna"));
    private static final Table<?> EXPEDIENTE = DSL.table(DSL.name("garantia", "registro_incumplimiento"));
    private static final Field<UUID> ID = DSL.field(DSL.name("lista_restriccion_interna", "id"), UUID.class);
    private static final Field<UUID> USUARIO =
            DSL.field(DSL.name("lista_restriccion_interna", "usuario_id"), UUID.class);
    private static final Field<UUID> ORIGEN =
            DSL.field(DSL.name("lista_restriccion_interna", "registro_origen_id"), UUID.class);
    private static final Field<String> NIVEL =
            DSL.field(DSL.name("lista_restriccion_interna", "nivel_restriccion"), String.class);
    private static final Field<String> MOTIVO =
            DSL.field(DSL.name("lista_restriccion_interna", "motivo"), String.class);
    private static final Field<OffsetDateTime> INCLUIDO =
            DSL.field(DSL.name("lista_restriccion_interna", "incluido_en"), OffsetDateTime.class);
    private static final Field<OffsetDateTime> HASTA =
            DSL.field(DSL.name("lista_restriccion_interna", "vigente_hasta"), OffsetDateTime.class);
    private static final Field<OffsetDateTime> RETIRADO =
            DSL.field(DSL.name("lista_restriccion_interna", "retirado_en"), OffsetDateTime.class);
    private static final Field<UUID> EXPEDIENTE_ID = DSL.field(DSL.name("registro_incumplimiento", "id"), UUID.class);

    private static final List<String> TIPOS_DE_COBRANZA = List.of(
            "APORTE_ATRASADO",
            "APORTE_IMPAGO",
            "APORTE_PARCIAL",
            "BENEFICIARIO_NO_CONTINUA_APORTANDO",
            "INCUMPLIMIENTO_AVAL",
            "INCUMPLIMIENTO_PLAN_REGULARIZACION",
            "PAGO_RECHAZADO_O_REVERSADO");

    public List<Fila> vigentes(DSLContext dsl, UUID quien, OffsetDateTime ahora, int limite, int desplazamiento) {
        Field<String> codigo = DSL.field(DSL.select(DSL.field(DSL.name("codigo_expediente"), String.class))
                        .from(EXPEDIENTE)
                        .where(EXPEDIENTE_ID.eq(ORIGEN)))
                .as("codigo");
        return dsl.select(ID, USUARIO, codigo, NIVEL, MOTIVO, INCLUIDO, HASTA)
                .from(LISTA)
                .where(vigentesDeOtros(quien, ahora))
                .orderBy(INCLUIDO, ID)
                .limit(limite)
                .offset(desplazamiento)
                .fetch(f -> new Fila(
                        f.get(ID),
                        f.get(USUARIO),
                        f.get(codigo),
                        f.get(NIVEL),
                        f.get(MOTIVO),
                        f.get(INCLUIDO),
                        f.get(HASTA)));
    }

    /** Si la restriccion es de las que Cobranza lleva. */
    public boolean esDeCobranza(DSLContext dsl, UUID restriccionId) {
        return dsl.fetchExists(LISTA, ID.eq(restriccionId).and(deExpedienteDeCobranza()));
    }

    /** Si una restriccion nacida de ese expediente seria de las que Cobranza lleva. */
    public boolean esExpedienteDeCobranza(DSLContext dsl, UUID expedienteId) {
        return dsl.fetchExists(
                EXPEDIENTE,
                EXPEDIENTE_ID
                        .eq(expedienteId)
                        .and(DSL.field(DSL.name("tipo"), String.class).in(TIPOS_DE_COBRANZA)));
    }

    public long contar(DSLContext dsl, UUID quien, OffsetDateTime ahora) {
        return dsl.fetchCount(LISTA, vigentesDeOtros(quien, ahora));
    }

    /** El levantamiento se motiva (R-GAR-05); el alcance y la vigencia son condicion de la misma escritura. */
    public boolean levantar(DSLContext dsl, UUID id, UUID quien, String motivo, OffsetDateTime ahora) {
        return dsl.update(LISTA)
                        .set(RETIRADO, ahora)
                        .set(DSL.field(DSL.name("retirado_por"), UUID.class), quien)
                        .set(DSL.field(DSL.name("motivo_retiro"), String.class), motivo)
                        .where(ID.eq(id).and(vigentesDeOtros(quien, ahora)))
                        .execute()
                == 1;
    }

    private static Condition vigentesDeOtros(UUID quien, OffsetDateTime ahora) {
        return RETIRADO.isNull().and(HASTA.isNull().or(HASTA.gt(ahora))).and(deCobranzaDeOtro(quien));
    }

    private static Condition deCobranzaDeOtro(UUID quien) {
        return USUARIO.ne(quien).and(deExpedienteDeCobranza());
    }

    private static Condition deExpedienteDeCobranza() {
        return DSL.exists(DSL.selectOne()
                .from(EXPEDIENTE)
                .where(EXPEDIENTE_ID
                        .eq(ORIGEN)
                        .and(DSL.field(DSL.name("tipo"), String.class).in(TIPOS_DE_COBRANZA))));
    }

    public record Fila(
            UUID restriccionId,
            UUID usuarioId,
            String codigoExpediente,
            String nivel,
            String motivo,
            OffsetDateTime incluidoEn,
            OffsetDateTime vigenteHasta) {}
}
