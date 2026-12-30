package bo.aportaya.tarifas.infraestructura;

import static bo.aportaya.tarifas.generado.Tables.COTIZACION_MANUAL;

import bo.aportaya.tarifas.dominio.CotizacionManual;
import bo.aportaya.tarifas.dominio.CotizacionManual.Correccion;
import bo.aportaya.tarifas.generado.tables.records.CotizacionManualRecord;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

/** {@code tarifas.cotizacion_manual}: se agrega y se resuelve una vez; nunca se corrige ni se borra (R-TAR-28). */
@Repository
public class CotizacionManualRepositorio {

    /** Agrega el pedido, o nada si ese dia ya tiene uno vivo o la clave ya se uso: quien llama mira cual de los dos fue. */
    public boolean agregar(DSLContext dsl, CotizacionManual c, UUID clave) {
        return dsl.insertInto(COTIZACION_MANUAL)
                        .set(COTIZACION_MANUAL.ID, c.id())
                        .set(COTIZACION_MANUAL.FECHA, c.fecha())
                        .set(COTIZACION_MANUAL.BOLIVIANOS_POR_DOLAR, c.bolivianosPorDolar())
                        .set(COTIZACION_MANUAL.FUENTE_NOMBRE, c.fuenteNombre())
                        .set(COTIZACION_MANUAL.FUENTE_URL, c.fuenteUrl())
                        .set(COTIZACION_MANUAL.PEDIDA_POR, c.pedidaPor())
                        .set(COTIZACION_MANUAL.PEDIDA_EN, c.pedidaEn())
                        .set(COTIZACION_MANUAL.ESTADO, c.estado())
                        .set(
                                COTIZACION_MANUAL.CORRIGE_ID,
                                c.corrige().map(Correccion::cotizacionId).orElse(null))
                        .set(
                                COTIZACION_MANUAL.MOTIVO_CORRECCION,
                                c.corrige().map(Correccion::motivo).orElse(null))
                        .set(COTIZACION_MANUAL.CLAVE_IDEMPOTENCIA, clave)
                        .onConflictDoNothing()
                        .execute()
                == 1;
    }

    /** Resuelve con la precondicion en la escritura: de dos a la vez, una sola. */
    public boolean resolver(DSLContext dsl, UUID id, String como, UUID quien, String motivo, OffsetDateTime ahora) {
        return dsl.update(COTIZACION_MANUAL)
                        .set(COTIZACION_MANUAL.ESTADO, como)
                        .set(COTIZACION_MANUAL.RESUELTA_POR, quien)
                        .set(COTIZACION_MANUAL.RESUELTA_EN, ahora)
                        .set(COTIZACION_MANUAL.MOTIVO_RECHAZO, CotizacionManual.RECHAZADA.equals(como) ? motivo : null)
                        .set(
                                COTIZACION_MANUAL.MOTIVO_AUTORIZACION,
                                CotizacionManual.AUTORIZADA.equals(como) ? motivo : null)
                        .where(COTIZACION_MANUAL.ID.eq(id))
                        .and(COTIZACION_MANUAL.ESTADO.eq(CotizacionManual.PEDIDA))
                        .execute()
                == 1;
    }

    /** La autorizada deja de regir porque otra la corrige: de dos correcciones a la vez, una sola la encuentra. */
    public boolean reemplazar(DSLContext dsl, UUID id, OffsetDateTime ahora) {
        return dsl.update(COTIZACION_MANUAL)
                        .set(COTIZACION_MANUAL.ESTADO, CotizacionManual.REEMPLAZADA)
                        .set(COTIZACION_MANUAL.REEMPLAZADA_EN, ahora)
                        .where(COTIZACION_MANUAL.ID.eq(id))
                        .and(COTIZACION_MANUAL.ESTADO.eq(CotizacionManual.AUTORIZADA))
                        .execute()
                == 1;
    }

    public Optional<CotizacionManual> ver(DSLContext dsl, UUID id) {
        return una(dsl, COTIZACION_MANUAL.ID.eq(id));
    }

    /** Para resolverla: si otra persona la esta resolviendo, espera y la lee ya resuelta. */
    public Optional<CotizacionManual> verParaResolver(DSLContext dsl, UUID id) {
        return dsl.selectFrom(COTIZACION_MANUAL)
                .where(COTIZACION_MANUAL.ID.eq(id))
                .forUpdate()
                .fetchOptional(CotizacionManualRepositorio::mapear);
    }

    /** La autorizada de ese dia: hay a lo sumo una. */
    public Optional<CotizacionManual> autorizadaDe(DSLContext dsl, LocalDate fecha) {
        return una(
                dsl, COTIZACION_MANUAL.FECHA.eq(fecha).and(COTIZACION_MANUAL.ESTADO.eq(CotizacionManual.AUTORIZADA)));
    }

    public Optional<CotizacionManual> porClave(DSLContext dsl, UUID clave) {
        return una(dsl, COTIZACION_MANUAL.CLAVE_IDEMPOTENCIA.eq(clave));
    }

    public List<CotizacionManual> ultimas(DSLContext dsl, int cuantas) {
        return dsl.selectFrom(COTIZACION_MANUAL)
                .orderBy(COTIZACION_MANUAL.FECHA.desc(), COTIZACION_MANUAL.PEDIDA_EN.desc(), COTIZACION_MANUAL.ID)
                .limit(cuantas)
                .fetch(CotizacionManualRepositorio::mapear);
    }

    private static Optional<CotizacionManual> una(DSLContext dsl, Condition condicion) {
        return dsl.selectFrom(COTIZACION_MANUAL).where(condicion).fetchOptional(CotizacionManualRepositorio::mapear);
    }

    private static CotizacionManual mapear(CotizacionManualRecord r) {
        return new CotizacionManual(
                r.getId(),
                r.getFecha(),
                r.getBolivianosPorDolar(),
                r.getFuenteNombre(),
                r.getFuenteUrl(),
                r.getEstado(),
                r.getPedidaPor(),
                r.getPedidaEn(),
                Optional.ofNullable(r.getResueltaPor()),
                Optional.ofNullable(r.getResueltaEn()),
                Optional.ofNullable(r.getMotivoRechazo()),
                Optional.ofNullable(r.getMotivoAutorizacion()),
                Optional.ofNullable(r.getCorrigeId()).map(id -> new Correccion(id, r.getMotivoCorreccion())),
                Optional.ofNullable(r.getReemplazadaEn()));
    }
}
