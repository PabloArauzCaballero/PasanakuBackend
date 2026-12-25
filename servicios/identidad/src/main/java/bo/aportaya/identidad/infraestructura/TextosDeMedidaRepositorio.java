package bo.aportaya.identidad.infraestructura;

import static bo.aportaya.identidad.generado.Tables.TEXTO_DE_MEDIDA_CUENTA;

import bo.aportaya.identidad.dominio.LoQueLeeLaPersona.Relacion;
import bo.aportaya.identidad.dominio.LoQueLeeLaPersona.Texto;
import bo.aportaya.identidad.dominio.LoQueLeeLaPersona.Tipo;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;

/** CU-134 · lo que se le dice a la persona. Un texto revisado no se edita (lo impide la base, R-SEG-21). */
public final class TextosDeMedidaRepositorio {

    public List<Texto> de(DSLContext dsl, UUID expedienteId) {
        return dsl.selectFrom(TEXTO_DE_MEDIDA_CUENTA)
                .where(TEXTO_DE_MEDIDA_CUENTA.EXPEDIENTE_MEDIDA_CUENTA_ID.eq(expedienteId))
                .orderBy(TEXTO_DE_MEDIDA_CUENTA.ESCRITO_EN, TEXTO_DE_MEDIDA_CUENTA.ID)
                .limit(100)
                .fetch(r -> new Texto(
                        r.getId(),
                        Tipo.valueOf(r.getTipo()),
                        Relacion.valueOf(r.getRelacionConCumplimiento()),
                        r.getTexto(),
                        r.getEscritoPor(),
                        r.getEscritoEn(),
                        r.getRevision(),
                        r.getObservacion(),
                        r.getRevisadoEn()));
    }

    public void escribirHechos(
            DSLContext dsl, UUID expedienteId, Relacion relacion, String texto, UUID por, OffsetDateTime ahora) {
        dsl.insertInto(TEXTO_DE_MEDIDA_CUENTA)
                .set(TEXTO_DE_MEDIDA_CUENTA.EXPEDIENTE_MEDIDA_CUENTA_ID, expedienteId)
                .set(TEXTO_DE_MEDIDA_CUENTA.TIPO, Tipo.HECHOS.name())
                .set(TEXTO_DE_MEDIDA_CUENTA.RELACION_CON_CUMPLIMIENTO, relacion.name())
                .set(TEXTO_DE_MEDIDA_CUENTA.TEXTO, texto)
                .set(TEXTO_DE_MEDIDA_CUENTA.ESCRITO_POR, por)
                .set(TEXTO_DE_MEDIDA_CUENTA.ESCRITO_EN, ahora)
                .execute();
    }

    /** Las razones las escribe quien decide, que es quien las revisa. */
    public void escribirRazones(DSLContext dsl, UUID expedienteId, String texto, UUID por, OffsetDateTime ahora) {
        dsl.insertInto(TEXTO_DE_MEDIDA_CUENTA)
                .set(TEXTO_DE_MEDIDA_CUENTA.EXPEDIENTE_MEDIDA_CUENTA_ID, expedienteId)
                .set(TEXTO_DE_MEDIDA_CUENTA.TIPO, Tipo.RAZONES.name())
                .set(TEXTO_DE_MEDIDA_CUENTA.RELACION_CON_CUMPLIMIENTO, Relacion.NINGUNA.name())
                .set(TEXTO_DE_MEDIDA_CUENTA.TEXTO, texto)
                .set(TEXTO_DE_MEDIDA_CUENTA.ESCRITO_POR, por)
                .set(TEXTO_DE_MEDIDA_CUENTA.ESCRITO_EN, ahora)
                .set(TEXTO_DE_MEDIDA_CUENTA.REVISION, "APROBADO")
                .set(TEXTO_DE_MEDIDA_CUENTA.REVISADO_POR, por)
                .set(TEXTO_DE_MEDIDA_CUENTA.REVISADO_EN, ahora)
                .execute();
    }

    public boolean revisar(
            DSLContext dsl, UUID textoId, String resultado, String observacion, UUID por, OffsetDateTime ahora) {
        return dsl.update(TEXTO_DE_MEDIDA_CUENTA)
                        .set(TEXTO_DE_MEDIDA_CUENTA.REVISION, resultado)
                        .set(TEXTO_DE_MEDIDA_CUENTA.OBSERVACION, observacion)
                        .set(TEXTO_DE_MEDIDA_CUENTA.REVISADO_POR, por)
                        .set(TEXTO_DE_MEDIDA_CUENTA.REVISADO_EN, ahora)
                        .where(TEXTO_DE_MEDIDA_CUENTA.ID.eq(textoId))
                        .and(TEXTO_DE_MEDIDA_CUENTA.REVISION.isNull())
                        .execute()
                == 1;
    }
}
