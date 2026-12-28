package bo.aportaya.nucleofinanciero.infraestructura;

import static bo.aportaya.nucleofinanciero.generado.Tables.ASIENTO_CONTABLE;
import static bo.aportaya.nucleofinanciero.generado.Tables.MOVIMIENTO_CONTABLE;

import bo.aportaya.plataforma.datos.Datos;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * Alta del asiento y sus movimientos. Append-only: no hay, ni habrá, un método que
 * actualice una fila de estas dos tablas — la base lo rechazaría (R-AUD-01).
 */
@Component
public class AsientoRepositorio {

    public record AsientoCreado(UUID id, long numero) {}

    public record AsientoExistente(UUID id, String origenTipo, UUID origenId, UUID grupoId, String estado) {}

    /** {@code auxiliarId}: la billetera de la que es la linea, si la cuenta es comun a muchas; puede ser nulo. */
    public record MovimientoExistente(
            UUID cuentaId, BigDecimal debe, BigDecimal haber, String moneda, UUID auxiliarId) {}

    /**
     * {@code periodo_contable_id} no se escribe aca: el periodo es del ERP y lo pone la base por la fecha del asiento
     * ({@code tg_asiento_periodo_abierto}, R-CTB-01). Si el de esa fecha ya cerro, va al siguiente abierto.
     */
    public AsientoCreado crear(
            DSLContext dsl,
            OffsetDateTime fecha,
            String glosa,
            String origenTipo,
            UUID origenId,
            Optional<UUID> grupoId,
            Optional<UUID> registradoPor,
            Optional<UUID> asientoReversaId) {
        // R-AUD-11: el estado y el enlace de reversa son la misma decisión, y la base
        // rechaza que se contradigan. Se derivan de un solo dato para que no puedan.
        String estado = asientoReversaId.isPresent() ? "REVERSADO" : "CONFIRMADO";
        return dsl.insertInto(ASIENTO_CONTABLE)
                .set(ASIENTO_CONTABLE.FECHA, fecha)
                .set(ASIENTO_CONTABLE.GLOSA, glosa)
                .set(ASIENTO_CONTABLE.ORIGEN_TIPO, origenTipo)
                .set(ASIENTO_CONTABLE.ORIGEN_ID, origenId)
                .set(ASIENTO_CONTABLE.GRUPO_ID, grupoId.orElse(null))
                .set(ASIENTO_CONTABLE.ESTADO, estado)
                .set(ASIENTO_CONTABLE.REGISTRADO_POR, registradoPor.orElse(null))
                .set(ASIENTO_CONTABLE.ASIENTO_REVERSA_ID, asientoReversaId.orElse(null))
                .returning(ASIENTO_CONTABLE.ID, ASIENTO_CONTABLE.NUMERO)
                .fetchOne(r -> new AsientoCreado(r.getId(), r.getNumero()));
    }

    public void agregarMovimiento(
            DSLContext dsl,
            UUID asientoId,
            UUID cuentaId,
            BigDecimal debe,
            BigDecimal haber,
            String moneda,
            UUID auxiliarId,
            String descripcion) {
        dsl.insertInto(MOVIMIENTO_CONTABLE)
                .set(MOVIMIENTO_CONTABLE.ASIENTO_ID, asientoId)
                .set(MOVIMIENTO_CONTABLE.CUENTA_ID, cuentaId)
                .set(MOVIMIENTO_CONTABLE.DEBE, debe)
                .set(MOVIMIENTO_CONTABLE.HABER, haber)
                .set(MOVIMIENTO_CONTABLE.MONEDA, moneda)
                .set(MOVIMIENTO_CONTABLE.AUXILIAR_ID, auxiliarId)
                .set(MOVIMIENTO_CONTABLE.DESCRIPCION, descripcion)
                .execute();
    }

    public Optional<AsientoExistente> porId(DSLContext dsl, UUID id) {
        return dsl.select(
                        ASIENTO_CONTABLE.ID,
                        ASIENTO_CONTABLE.ORIGEN_TIPO,
                        ASIENTO_CONTABLE.ORIGEN_ID,
                        ASIENTO_CONTABLE.GRUPO_ID,
                        ASIENTO_CONTABLE.ESTADO)
                .from(ASIENTO_CONTABLE)
                .where(ASIENTO_CONTABLE.ID.eq(id))
                .fetchOptional(r -> new AsientoExistente(r.value1(), r.value2(), r.value3(), r.value4(), r.value5()));
    }

    /**
     * El asiento a corregir de ese hecho: el ultimo confirmado de ese origen que todavia no tiene un
     * inverso que apunte a el. Vacio si nunca llego (el evento de la reversa se adelanto al de la
     * aplicacion) o si ya fue reversado (reintento de la reversa).
     */
    public Optional<UUID> originalSinReversar(DSLContext dsl, String origenTipo, UUID origenId) {
        return dsl.select(ASIENTO_CONTABLE.ID)
                .from(ASIENTO_CONTABLE)
                .where(ASIENTO_CONTABLE.ORIGEN_TIPO.eq(origenTipo))
                .and(ASIENTO_CONTABLE.ORIGEN_ID.eq(origenId))
                .and(ASIENTO_CONTABLE.ESTADO.eq("CONFIRMADO"))
                .andNotExists(DSL.selectOne()
                        .from(ASIENTO_CONTABLE.as("inverso"))
                        .where(ASIENTO_CONTABLE.as("inverso").ASIENTO_REVERSA_ID.eq(ASIENTO_CONTABLE.ID)))
                .orderBy(ASIENTO_CONTABLE.NUMERO.desc())
                .limit(1)
                .fetchOptional(r -> r.value1());
    }

    /** Si la base le encontro un mes abierto. Sin mes, ningun balance lo suma. */
    public boolean tienePeriodo(DSLContext dsl, UUID id) {
        return dsl.fetchExists(DSL.selectOne()
                .from(ASIENTO_CONTABLE)
                .where(ASIENTO_CONTABLE.ID.eq(id))
                .and(ASIENTO_CONTABLE.PERIODO_CONTABLE_ID.isNotNull()));
    }

    /** Un asiento de un origen, con el original al que reversa (si es una reversa de CU-24). */
    public record AsientoDelOrigen(UUID id, long numero, UUID asientoReversaId) {}

    /**
     * Todos los asientos de un origen, en el orden en que entraron al libro (numero ascendente). Lo usa quien asienta una
     * correccion parcial de un hecho ya asentado (p. ej. la devolucion de una comision) para ver el original y lo que ya
     * se corrigio. Solo lectura.
     */
    public List<AsientoDelOrigen> delOrigen(DSLContext dsl, String origenTipo, UUID origenId) {
        return dsl.select(ASIENTO_CONTABLE.ID, ASIENTO_CONTABLE.NUMERO, ASIENTO_CONTABLE.ASIENTO_REVERSA_ID)
                .from(ASIENTO_CONTABLE)
                .where(ASIENTO_CONTABLE.ORIGEN_TIPO.eq(origenTipo))
                .and(ASIENTO_CONTABLE.ORIGEN_ID.eq(origenId))
                // Las reversas de CU-24 se escriben REVERSADO (R-AUD-11): tambien cuentan como correccion ya hecha.
                .and(ASIENTO_CONTABLE.ESTADO.in("CONFIRMADO", "REVERSADO"))
                .orderBy(ASIENTO_CONTABLE.NUMERO.asc())
                .fetch(r -> new AsientoDelOrigen(r.value1(), r.value2(), r.value3()));
    }

    /**
     * Serializa, dentro de la transaccion, a quienes asientan sobre el MISMO origen. Es un candado de aviso y no un
     * {@code FOR UPDATE}: el rol de la aplicacion no tiene {@code UPDATE} sobre el mayor (append-only, regla 91.2.5).
     */
    public void bloquearOrigen(DSLContext dsl, String origenTipo, UUID origenId) {
        dsl.execute("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", "mayor:" + origenTipo + ":" + origenId);
    }

    public List<MovimientoExistente> movimientosDe(DSLContext dsl, UUID asientoId) {
        return dsl.select(
                        MOVIMIENTO_CONTABLE.CUENTA_ID,
                        MOVIMIENTO_CONTABLE.DEBE,
                        MOVIMIENTO_CONTABLE.HABER,
                        MOVIMIENTO_CONTABLE.MONEDA,
                        MOVIMIENTO_CONTABLE.AUXILIAR_ID)
                .from(MOVIMIENTO_CONTABLE)
                .where(MOVIMIENTO_CONTABLE.ASIENTO_ID.eq(asientoId))
                .fetch(r -> new MovimientoExistente(r.value1(), r.value2(), r.value3(), r.value4(), r.value5()));
    }

    /**
     * El asiento de una operacion que no lo lleva enlazado porque se le agrego despues (el libro es append-only): apunta a ella por
     * su origen. Las de un socio no entran: su asiento llega por evento y su contra-asiento tambien.
     */
    public Optional<UUID> asientoAgregado(DSLContext dsl, UUID transaccionId) {
        return Datos.comoSistema(dsl, () -> dsl.fetchOptional(
                        """
                                SELECT a.id FROM nucleo_financiero.asiento_contable a
                                 WHERE a.origen_tipo = 'BILLETERA' AND a.origen_id = ? AND a.asiento_reversa_id IS NULL
                                   AND NOT EXISTS (SELECT 1 FROM nucleo_financiero.movimiento_billetera m
                                                     JOIN nucleo_financiero.cuenta_billetera c ON c.id = m.cuenta_billetera_id
                                                    WHERE m.transaccion_id = a.origen_id AND c.tipo = 'SOCIO_COMERCIAL')
                                 ORDER BY a.numero LIMIT 1
                                """,
                        transaccionId)
                .map(f -> f.get(0, UUID.class)));
    }
}
