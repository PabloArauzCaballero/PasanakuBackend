package bo.aportaya.grupos.infraestructura;

import static bo.aportaya.grupos.generado.Tables.CUPO;
import static bo.aportaya.grupos.generado.Tables.GRUPO;
import static bo.aportaya.grupos.generado.Tables.SORTEO_TURNOS;

import bo.aportaya.grupos.dominio.SnapshotDeSorteo;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** El sorteo y sus turnos. */
@Component
public class SorteoRepositorio {

    /** Un grupo a medio armar no se sortea: quedan cupos libres. Los que dejo afuera el inicio al 75 % no cuentan. */
    public boolean estaConformado(DSLContext dsl, UUID grupoId) {
        var delCiclo = CUPO.GRUPO_ID
                .eq(grupoId)
                .and(CUPO.NUMERO.le(dsl.select(GRUPO.CUPOS_TOTALES)
                        .from(GRUPO)
                        .where(GRUPO.ID.eq(grupoId))
                        .asField()));
        return dsl.fetchCount(CUPO, delCiclo.and(CUPO.ESTADO.ne("OCUPADO"))) == 0 && dsl.fetchCount(CUPO, delCiclo) > 0;
    }

    /** La fila es append-only: el hash publicado no admite {@code UPDATE}. */
    public UUID comprometer(
            DSLContext dsl,
            UUID grupoId,
            String hash,
            String algoritmo,
            UUID ejecutadoPor,
            OffsetDateTime ahora,
            Optional<OffsetDateTime> fechaPrevista,
            List<String> entropiasComprometidas) {
        return dsl.insertInto(SORTEO_TURNOS)
                .set(SORTEO_TURNOS.GRUPO_ID, grupoId)
                .set(SORTEO_TURNOS.ALGORITMO, algoritmo)
                .set(SORTEO_TURNOS.ESTADO, "COMPROMETIDO")
                .set(SORTEO_TURNOS.HASH_SEMILLA_PREVIO, hash)
                .set(SORTEO_TURNOS.FECHA_COMPROMISO, ahora)
                .set(SORTEO_TURNOS.FECHA_REVELADO_PREVISTA, fechaPrevista.orElse(null))
                .set(
                        SORTEO_TURNOS.APORTES_ENTROPIA,
                        org.jooq.JSONB.valueOf(ListasDeSorteo.comoJson(entropiasComprometidas)))
                .set(SORTEO_TURNOS.SEMILLA_PUBLICA, "")
                .set(SORTEO_TURNOS.RESULTADO, org.jooq.JSONB.valueOf("[]"))
                .set(SORTEO_TURNOS.EJECUTADO_POR, ejecutadoPor)
                .set(SORTEO_TURNOS.FECHA_EJECUCION, ahora)
                .returning(SORTEO_TURNOS.ID)
                .fetchOne(SORTEO_TURNOS.ID);
    }

    public void revelar(DSLContext dsl, UUID sorteoId, String semilla, String resultadoJson, OffsetDateTime ahora) {
        dsl.update(SORTEO_TURNOS)
                .set(SORTEO_TURNOS.ESTADO, "REVELADO")
                .set(SORTEO_TURNOS.SEMILLA_SERVIDOR, semilla)
                .set(SORTEO_TURNOS.SEMILLA_PUBLICA, semilla)
                .set(SORTEO_TURNOS.RESULTADO, org.jooq.JSONB.valueOf(resultadoJson))
                .set(SORTEO_TURNOS.FECHA_EJECUCION, ahora)
                .where(SORTEO_TURNOS.ID.eq(sorteoId))
                .execute();
    }

    /** Igual que {@link #revelar(DSLContext, UUID, String, String, OffsetDateTime)}, con la permutacion de cupos. */
    public void revelar(DSLContext dsl, UUID sorteoId, String semilla, List<UUID> cuposEnOrden, OffsetDateTime ahora) {
        revelar(
                dsl,
                sorteoId,
                semilla,
                ListasDeSorteo.comoJson(
                        cuposEnOrden.stream().map(UUID::toString).toList()),
                ahora);
    }

    /** Los cupos ocupados, con su participante, en orden de numero: el plantel que se congela. */
    public List<SnapshotDeSorteo.CupoCongelado> plantelOcupado(DSLContext dsl, UUID grupoId) {
        return dsl.fetch(
                        "SELECT numero, id, participante_id FROM grupos.cupo WHERE grupo_id = ? AND estado = 'OCUPADO' ORDER BY numero",
                        grupoId)
                .map(f -> new SnapshotDeSorteo.CupoCongelado(
                        f.get("numero", Integer.class), f.get("id", UUID.class), f.get("participante_id", UUID.class)));
    }

    /** El calendario del grupo, en orden de periodo. */
    public List<SnapshotDeSorteo.PeriodoCongelado> calendarioDelGrupo(DSLContext dsl, UUID grupoId) {
        return dsl.fetch(
                        "SELECT numero, id, fecha_limite_pago FROM grupos.periodo WHERE grupo_id = ? ORDER BY numero",
                        grupoId)
                .map(f -> new SnapshotDeSorteo.PeriodoCongelado(
                        f.get("numero", Integer.class),
                        f.get("id", UUID.class),
                        f.get("fecha_limite_pago", java.time.LocalDate.class)));
    }

    /** Las reglas del grupo que el sorteo da por sentadas, en texto canonico (clave=valor por linea). */
    public String reglasDelGrupo(DSLContext dsl, UUID grupoId) {
        var g = dsl.fetchOne(
                "SELECT monto_aporte, moneda, periodicidad, dia_cobro, num_periodos, cupos_totales, fecha_inicio FROM grupos.grupo WHERE id = ?",
                grupoId);
        if (g == null) return "";
        return "monto=" + g.get("monto_aporte", BigDecimal.class).toPlainString()
                + "\nmoneda=" + g.get("moneda", String.class)
                + "\nperiodicidad=" + g.get("periodicidad", String.class)
                + "\ndiaCobro=" + g.get("dia_cobro")
                + "\nperiodos=" + g.get("num_periodos")
                + "\ncupos=" + g.get("cupos_totales")
                + "\nfechaInicio=" + g.get("fecha_inicio");
    }

    /** Congela el plantel, el calendario y las reglas junto con la semilla sellada. Una sola vez por sorteo. */
    public void guardarSnapshot(
            DSLContext dsl,
            UUID sorteoId,
            UUID grupoId,
            SnapshotDeSorteo snapshot,
            String semillaSellada,
            UUID correlacion,
            OffsetDateTime ahora) {
        dsl.execute(
                """
            INSERT INTO grupos.snapshot_sorteo
            (id,sorteo_id,grupo_id,roster,periodos,reglas,hash_snapshot,semilla_sellada,congelado_en,correlacion_id)
            VALUES (gen_random_uuid(),?,?,?,?,?,?,?,?::timestamptz,?)
            """,
                sorteoId,
                grupoId,
                snapshot.rosterCanonico(),
                snapshot.periodosCanonico(),
                snapshot.reglas(),
                snapshot.hash(),
                semillaSellada,
                ahora,
                correlacion);
    }
}
