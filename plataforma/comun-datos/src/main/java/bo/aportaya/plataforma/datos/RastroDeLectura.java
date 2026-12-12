package bo.aportaya.plataforma.datos;

import java.time.OffsetDateTime;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;

/**
 * D9 · rastro de LECTURA de datos de otra persona en {@code comun.registro_acceso_datos} (R-SEG-02, regla 90.2.7).
 * Cada servicio lo escribe con su propio rol y en la MISMA transaccion que la lectura: si el rastro no se puede
 * escribir, la lectura falla y no se muestra nada. Una fila por persona afectada. El rastro no carga contenido: ni
 * importes ni valores; la justificacion es una constante del caso de uso, nunca texto del usuario.
 *
 * <p>Falla cerrado ante origen o justificacion ausentes: un rastro sin IP o sin motivo no es un rastro valido.
 */
public final class RastroDeLectura {

    private static final int JUSTIFICACION_MINIMA = 10;

    private RastroDeLectura() {}

    public static void registrar(
            DSLContext dsl,
            UUID consultor,
            UUID afectado,
            String tipoDato,
            String justificacion,
            String ipOrigen,
            OffsetDateTime ahora) {
        if (ipOrigen == null || ipOrigen.isBlank()) {
            throw new IllegalArgumentException("El rastro de una lectura ajena exige el origen de la peticion.");
        }
        if (justificacion == null || justificacion.strip().length() < JUSTIFICACION_MINIMA) {
            throw new IllegalArgumentException(
                    "El rastro de una lectura exige una justificacion fija del caso de uso.");
        }
        if (consultor == null || afectado == null) {
            throw new IllegalArgumentException("El rastro exige quien lee y a quien se lee.");
        }
        dsl.insertInto(DSL.table(DSL.name("comun", "registro_acceso_datos")))
                .set(DSL.field(DSL.name("usuario_consultor_id"), UUID.class), consultor)
                .set(DSL.field(DSL.name("usuario_afectado_id"), UUID.class), afectado)
                .set(DSL.field(DSL.name("tipo_dato"), String.class), tipoDato)
                .set(DSL.field(DSL.name("operacion"), String.class), "LECTURA")
                .set(DSL.field(DSL.name("justificacion"), String.class), justificacion)
                .set(DSL.field(DSL.name("cantidad_registros"), Integer.class), 1)
                .set(
                        DSL.field(DSL.name("ip_origen"), String.class),
                        DSL.field("cast({0} as inet)", String.class, DSL.val(ipOrigen)))
                .set(DSL.field(DSL.name("fecha_hora"), OffsetDateTime.class), ahora)
                .execute();
    }
}
