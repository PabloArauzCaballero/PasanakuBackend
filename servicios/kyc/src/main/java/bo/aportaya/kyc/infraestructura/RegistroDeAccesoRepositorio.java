package bo.aportaya.kyc.infraestructura;

import java.time.OffsetDateTime;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * H4.S3.M5 (regla 90.2.7) · quien leyo datos del expediente de identidad de quien, cuando, desde donde y por que.
 *
 * <p>Es la misma bitacora de lectura que ya usan identidad ({@code ParticipantesRepositorio#registrarLectura}, CU-134) y
 * entregas ({@code LecturaDelBeneficiarioRepositorio}): {@code comun.registro_acceso_datos}, append-only, con
 * {@code INSERT} para {@code svc_kyc} y {@code UPDATE}/{@code DELETE} revocados ({@code sql/00_base/03_permisos.sql}).
 * No se crea otra. Se escribe en la MISMA transaccion que la lectura: si el rastro no se puede escribir, la lectura
 * tampoco sale. Nunca se guarda el dato leido, solo el hecho de haberlo leido.
 */
@Component
public class RegistroDeAccesoRepositorio {

    /** El {@code tipo_dato} del catalogo cerrado ({@code ck_registro_acceso_datos_tipo_dato}) que cubre el expediente. */
    public static final String DOCUMENTO_IDENTIDAD = "DOCUMENTO_IDENTIDAD";

    public void registrar(
            DSLContext dsl,
            UUID consultor,
            UUID afectado,
            String operacion,
            String justificacion,
            String ip,
            OffsetDateTime ahora) {
        dsl.insertInto(DSL.table(DSL.name("comun", "registro_acceso_datos")))
                .set(DSL.field(DSL.name("usuario_consultor_id"), UUID.class), consultor)
                .set(DSL.field(DSL.name("usuario_afectado_id"), UUID.class), afectado)
                .set(DSL.field(DSL.name("tipo_dato"), String.class), DOCUMENTO_IDENTIDAD)
                .set(DSL.field(DSL.name("operacion"), String.class), operacion)
                .set(DSL.field(DSL.name("justificacion"), String.class), justificacion)
                .set(DSL.field(DSL.name("cantidad_registros"), Integer.class), 1)
                .set(
                        DSL.field(DSL.name("ip_origen"), String.class),
                        DSL.field("cast({0} as inet)", String.class, DSL.val(ip)))
                .set(DSL.field(DSL.name("fecha_hora"), OffsetDateTime.class), ahora)
                .execute();
    }
}
