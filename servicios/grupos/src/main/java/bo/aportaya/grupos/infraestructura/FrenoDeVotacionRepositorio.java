package bo.aportaya.grupos.infraestructura;

import static bo.aportaya.grupos.generado.Tables.ACUERDO;
import static bo.aportaya.grupos.generado.Tables.FRENO_ACUERDO;
import static bo.aportaya.grupos.generado.Tables.GRUPO;
import static bo.aportaya.grupos.generado.Tables.VOTO_PARTICIPANTE;

import bo.aportaya.grupos.dominio.TipoDeAcuerdo;
import bo.aportaya.grupos.dominio.VotacionParaFrenar;
import bo.aportaya.grupos.dominio.VotacionParaFrenar.Freno;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/** Las votaciones que busca el backoffice y la constancia de las que freno. Se lee y se escribe con contexto de sistema. */
@Component
public class FrenoDeVotacionRepositorio {

    private static final int FILAS = 50;

    public Optional<Freno> frenoDe(DSLContext dsl, UUID acuerdoId) {
        return dsl.selectFrom(FRENO_ACUERDO)
                .where(FRENO_ACUERDO.ACUERDO_ID.eq(acuerdoId))
                .fetchOptional(FrenoDeVotacionRepositorio::freno);
    }

    public void registrar(DSLContext dsl, UUID acuerdoId, Freno freno) {
        dsl.insertInto(FRENO_ACUERDO)
                .set(FRENO_ACUERDO.ACUERDO_ID, acuerdoId)
                .set(FRENO_ACUERDO.MOTIVO, freno.motivo())
                .set(FRENO_ACUERDO.FRENADO_POR, freno.frenadoPor())
                .set(FRENO_ACUERDO.FRENADO_EN, freno.frenadoEn())
                .execute();
    }

    public String nombreDelGrupo(DSLContext dsl, UUID grupoId) {
        return dsl.select(GRUPO.NOMBRE).from(GRUPO).where(GRUPO.ID.eq(grupoId)).fetchOne(GRUPO.NOMBRE);
    }

    /** Por nombre o codigo del grupo, o por el identificador del grupo o de la votacion. Las abiertas primero. */
    public List<VotacionParaFrenar> buscar(DSLContext dsl, String texto, boolean soloAbiertas) {
        Condition donde = identificador(texto)
                .map(id -> ACUERDO.ID.eq(id).or(ACUERDO.GRUPO_ID.eq(id)))
                // containsIgnoreCase escapa los comodines: «50%» busca eso y no cualquier cosa.
                .orElseGet(
                        () -> GRUPO.NOMBRE.containsIgnoreCase(texto).or(GRUPO.CODIGO_PUBLICO.equalIgnoreCase(texto)));
        if (soloAbiertas) {
            donde = donde.and(ACUERDO.ESTADO.eq("ABIERTO"));
        }
        var votos = DSL.field(
                DSL.select(DSL.count()).from(VOTO_PARTICIPANTE).where(VOTO_PARTICIPANTE.ACUERDO_ID.eq(ACUERDO.ID)));
        return dsl.select(ACUERDO.fields())
                .select(GRUPO.CODIGO_PUBLICO, GRUPO.NOMBRE, votos)
                .select(FRENO_ACUERDO.MOTIVO, FRENO_ACUERDO.FRENADO_POR, FRENO_ACUERDO.FRENADO_EN)
                .from(ACUERDO)
                .join(GRUPO)
                .on(GRUPO.ID.eq(ACUERDO.GRUPO_ID))
                .leftJoin(FRENO_ACUERDO)
                .on(FRENO_ACUERDO.ACUERDO_ID.eq(ACUERDO.ID))
                .where(donde)
                .orderBy(ACUERDO.ESTADO.ne("ABIERTO"), ACUERDO.ABIERTO_EN.desc(), ACUERDO.ID)
                .limit(FILAS)
                .fetch(r -> new VotacionParaFrenar(
                        r.get(ACUERDO.ID),
                        r.get(ACUERDO.GRUPO_ID),
                        r.get(GRUPO.CODIGO_PUBLICO),
                        r.get(GRUPO.NOMBRE),
                        TipoDeAcuerdo.valueOf(r.get(ACUERDO.TIPO)),
                        r.get(ACUERDO.ESTADO),
                        r.get(ACUERDO.DESCRIPCION),
                        r.get(ACUERDO.PROPUESTO_POR),
                        r.get(votos),
                        r.get(ACUERDO.ABIERTO_EN),
                        r.get(ACUERDO.CIERRA_EN),
                        r.get(FRENO_ACUERDO.MOTIVO) == null ? Optional.empty() : Optional.of(freno(r))));
    }

    private static Optional<UUID> identificador(String texto) {
        try {
            return texto.length() == 36 ? Optional.of(UUID.fromString(texto)) : Optional.empty();
        } catch (IllegalArgumentException noEsUnIdentificador) {
            return Optional.empty();
        }
    }

    private static Freno freno(Record r) {
        return new Freno(
                r.get(FRENO_ACUERDO.MOTIVO), r.get(FRENO_ACUERDO.FRENADO_POR), r.get(FRENO_ACUERDO.FRENADO_EN));
    }
}
