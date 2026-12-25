package bo.aportaya.garantia.infraestructura;

import bo.aportaya.garantia.dominio.AvisoGuardado.Tipo;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * {@code constancia_aviso_expediente} (R-GAR-21): desde cuando corre cada plazo del expediente. Solo altas, y una que valga
 * por tipo y origen: repetirla no mueve su fecha (lo exige la base). La que corria mientras la persona no podia entrar a su
 * cuenta deja de valer y se puede reemplazar ({@code fn_gar_constancia_vale}, R-GAR-22). Con las dos vale el limite mas tardio, porque el aviso pudo
 * decirle a la persona una fecha posterior a la que vio al abrir su caso.
 */
public class ConstanciasDeAviso {

    /** Como se entero la persona. */
    public enum Origen {
        AVISO,
        APP
    }

    /** El limite de un aviso que no abre plazo: rige enseguida, y la base exige una fecha posterior a la del aviso. */
    public static OffsetDateTime sinPlazo(OffsetDateTime desde) {
        return desde.plusSeconds(1);
    }

    /** {@code false} si ya habia una que vale de ese tipo y origen. Se llama con el expediente bloqueado. */
    public boolean registrar(
            DSLContext dsl,
            UUID expedienteId,
            Tipo tipo,
            Origen origen,
            OffsetDateTime guardadoEn,
            OffsetDateTime limite,
            UUID eventoId,
            OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        INSERT INTO garantia.constancia_aviso_expediente
                            (registro_id, tipo, origen, guardado_en, limite, evento_id, registrada_en)
                        SELECT r.id, ?, ?, ?::timestamptz, ?::timestamptz, ?::uuid, ?::timestamptz
                          FROM garantia.registro_incumplimiento r
                         WHERE r.id = ?
                           AND NOT EXISTS (
                                 SELECT 1 FROM garantia.constancia_aviso_expediente c
                                  WHERE c.registro_id = r.id AND c.tipo = ? AND c.origen = ?
                                    AND garantia.fn_gar_constancia_vale(c.registro_id, c.guardado_en, c.limite))
                        ON CONFLICT DO NOTHING
                        """,
                        tipo.name(),
                        origen.name(),
                        guardadoEn,
                        limite,
                        eventoId,
                        ahora,
                        expedienteId,
                        tipo.name(),
                        origen.name())
                == 1;
    }

    /** Hasta cuando puede responder. Vacio: no consta el aviso, asi que el plazo todavia no corre. */
    public Optional<OffsetDateTime> limite(DSLContext dsl, UUID expedienteId, Tipo tipo) {
        return dsl.fetchOptional(
                        """
                        SELECT max(c.limite) FROM garantia.constancia_aviso_expediente c
                         WHERE c.registro_id = ? AND c.tipo = ?
                           AND garantia.fn_gar_constancia_vale(c.registro_id, c.guardado_en, c.limite)
                        """,
                        expedienteId,
                        tipo.name())
                .map(f -> f.get(0, OffsetDateTime.class));
    }
}
