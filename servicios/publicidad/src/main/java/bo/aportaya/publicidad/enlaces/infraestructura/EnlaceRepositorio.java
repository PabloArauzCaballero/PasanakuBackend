package bo.aportaya.publicidad.enlaces.infraestructura;

import static bo.aportaya.publicidad.generado.Tables.ENLACE_CORTO;
import static bo.aportaya.publicidad.generado.Tables.PROPUESTA_DESTINO_ENLACE;

import bo.aportaya.publicidad.enlaces.dominio.Enlace;
import bo.aportaya.publicidad.enlaces.dominio.Enlace.Propuesta;
import bo.aportaya.publicidad.enlaces.dominio.EnlaceAbierto;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.SelectOnConditionStep;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/** {@code enlace_corto} con su propuesta pendiente. */
@Component
public class EnlaceRepositorio {

    private static final String PENDIENTE = "PENDIENTE";

    public void crear(
            DSLContext dsl,
            UUID id,
            String codigo,
            String nombre,
            OffsetDateTime venceEn,
            UUID autor,
            OffsetDateTime ahora) {
        dsl.insertInto(ENLACE_CORTO)
                .set(ENLACE_CORTO.ID, id)
                .set(ENLACE_CORTO.CODIGO, codigo)
                .set(ENLACE_CORTO.NOMBRE, nombre)
                .set(ENLACE_CORTO.ESTADO, Enlace.SIN_DESTINO)
                .set(ENLACE_CORTO.VENCE_EN, venceEn)
                .set(ENLACE_CORTO.VERSION, 1)
                .set(ENLACE_CORTO.CREADO_POR, autor)
                .set(ENLACE_CORTO.CREADO_EN, ahora)
                .set(ENLACE_CORTO.ACTUALIZADO_EN, ahora)
                .execute();
    }

    public Optional<Enlace> uno(DSLContext dsl, UUID id) {
        return conPendiente(dsl).where(ENLACE_CORTO.ID.eq(id)).fetchOptional(EnlaceRepositorio::enlace);
    }

    /**
     * El enlace con su fila bloqueada: todo cambio (del enlace o de su propuesta) pasa por aca primero, asi dos personas a
     * la vez se ordenan y la segunda decide sobre lo que dejo la primera.
     */
    public Optional<Enlace> bloqueado(DSLContext dsl, UUID id) {
        dsl.select(ENLACE_CORTO.ID)
                .from(ENLACE_CORTO)
                .where(ENLACE_CORTO.ID.eq(id))
                .forUpdate()
                .fetch();
        // En otra sentencia: con READ COMMITTED la espera del bloqueo no refresca lo que ya leyo la misma consulta.
        return uno(dsl, id);
    }

    public void sinApp(DSLContext dsl, UUID id, String sinApp) {
        dsl.update(ENLACE_CORTO)
                .set(ENLACE_CORTO.SIN_APP, sinApp)
                .where(ENLACE_CORTO.ID.eq(id))
                .execute();
    }

    public void editar(DSLContext dsl, UUID id, String nombre, OffsetDateTime venceEn, OffsetDateTime ahora) {
        dsl.update(ENLACE_CORTO)
                .set(ENLACE_CORTO.NOMBRE, nombre)
                .set(ENLACE_CORTO.VENCE_EN, venceEn)
                .set(ENLACE_CORTO.VERSION, ENLACE_CORTO.VERSION.plus(1))
                .set(ENLACE_CORTO.ACTUALIZADO_EN, ahora)
                .where(ENLACE_CORTO.ID.eq(id))
                .execute();
    }

    public void cambiarEstado(DSLContext dsl, UUID id, String estado, OffsetDateTime ahora) {
        dsl.update(ENLACE_CORTO)
                .set(ENLACE_CORTO.ESTADO, estado)
                .set(ENLACE_CORTO.VERSION, ENLACE_CORTO.VERSION.plus(1))
                .set(ENLACE_CORTO.ACTUALIZADO_EN, ahora)
                .where(ENLACE_CORTO.ID.eq(id))
                .execute();
    }

    /** Publica un destino ya aprobado. Un enlace en pausa sigue en pausa: publicar no es reanudar. */
    public void publicarDestino(DSLContext dsl, UUID id, String destino, OffsetDateTime ahora) {
        dsl.update(ENLACE_CORTO)
                .set(ENLACE_CORTO.DESTINO_VIGENTE, destino)
                .set(
                        ENLACE_CORTO.ESTADO,
                        DSL.when(ENLACE_CORTO.ESTADO.eq(Enlace.SIN_DESTINO), Enlace.ACTIVO)
                                .otherwise(ENLACE_CORTO.ESTADO))
                .set(ENLACE_CORTO.VERSION, ENLACE_CORTO.VERSION.plus(1))
                .set(ENLACE_CORTO.ACTUALIZADO_EN, ahora)
                .where(ENLACE_CORTO.ID.eq(id))
                .execute();
    }

    /** Sube la version sin cambiar el enlace: hay una propuesta nueva o una menos, y quien lo tenia abierto debe verlo. */
    public void marcarCambio(DSLContext dsl, UUID id, OffsetDateTime ahora) {
        dsl.update(ENLACE_CORTO)
                .set(ENLACE_CORTO.VERSION, ENLACE_CORTO.VERSION.plus(1))
                .set(ENLACE_CORTO.ACTUALIZADO_EN, ahora)
                .where(ENLACE_CORTO.ID.eq(id))
                .execute();
    }

    /** El destino al que hay que redirigir AHORA, o vacio por cualquier motivo: quien pregunta no se entera de cual. */
    public Optional<EnlaceAbierto> abierto(DSLContext dsl, String codigo, OffsetDateTime ahora) {
        return dsl.select(ENLACE_CORTO.ID, ENLACE_CORTO.DESTINO_VIGENTE, ENLACE_CORTO.SIN_APP)
                .from(ENLACE_CORTO)
                .where(ENLACE_CORTO.CODIGO.eq(codigo))
                .and(ENLACE_CORTO.ESTADO.eq(Enlace.ACTIVO))
                .and(ENLACE_CORTO.VENCE_EN.isNull().or(ENLACE_CORTO.VENCE_EN.gt(ahora)))
                .fetchOptional(
                        f -> new EnlaceAbierto(f.value1(), f.value2(), f.value3() == null ? Enlace.WEB : f.value3()));
    }

    public List<Enlace> pagina(DSLContext dsl, Filtro filtro, OffsetDateTime ahora, int limite) {
        Condition donde = DSL.noCondition();
        if (filtro.situacion() != null) {
            donde = donde.and(enSituacion(filtro.situacion(), ahora));
        }
        if (filtro.porAprobar()) {
            donde = donde.and(PROPUESTA_DESTINO_ENLACE.ID.isNotNull());
        }
        if (filtro.despuesDeFecha() != null) {
            donde = donde.and(
                    DSL.row(ENLACE_CORTO.CREADO_EN, ENLACE_CORTO.ID).lt(filtro.despuesDeFecha(), filtro.despuesDeId()));
        }
        return conPendiente(dsl)
                .where(donde)
                .orderBy(ENLACE_CORTO.CREADO_EN.desc(), ENLACE_CORTO.ID.desc())
                .limit(limite)
                .fetch(EnlaceRepositorio::enlace);
    }

    public record Filtro(String situacion, boolean porAprobar, OffsetDateTime despuesDeFecha, UUID despuesDeId) {}

    private static Condition enSituacion(String situacion, OffsetDateTime ahora) {
        Condition vencido = ENLACE_CORTO.VENCE_EN.isNotNull().and(ENLACE_CORTO.VENCE_EN.le(ahora));
        return switch (situacion) {
            case Enlace.VENCIDO -> ENLACE_CORTO.ESTADO.eq(Enlace.ACTIVO).and(vencido);
            case Enlace.ACTIVO -> ENLACE_CORTO.ESTADO.eq(Enlace.ACTIVO).and(DSL.not(vencido));
            default -> ENLACE_CORTO.ESTADO.eq(situacion);
        };
    }

    private static SelectOnConditionStep<Record> conPendiente(DSLContext dsl) {
        return dsl.select(ENLACE_CORTO.fields())
                .select(PROPUESTA_DESTINO_ENLACE.fields())
                .from(ENLACE_CORTO)
                .leftJoin(PROPUESTA_DESTINO_ENLACE)
                .on(PROPUESTA_DESTINO_ENLACE.ENLACE_CORTO_ID.eq(ENLACE_CORTO.ID))
                .and(PROPUESTA_DESTINO_ENLACE.ESTADO.eq(PENDIENTE));
    }

    private static Enlace enlace(Record f) {
        Optional<Propuesta> pendiente = Optional.ofNullable(f.get(PROPUESTA_DESTINO_ENLACE.ID))
                .map(id -> new Propuesta(
                        id,
                        f.get(PROPUESTA_DESTINO_ENLACE.DESTINO),
                        f.get(PROPUESTA_DESTINO_ENLACE.ANFITRION),
                        f.get(PROPUESTA_DESTINO_ENLACE.MOTIVO),
                        f.get(PROPUESTA_DESTINO_ENLACE.PROPUESTA_POR),
                        f.get(PROPUESTA_DESTINO_ENLACE.PROPUESTA_EN)));
        return new Enlace(
                f.get(ENLACE_CORTO.ID),
                f.get(ENLACE_CORTO.CODIGO),
                f.get(ENLACE_CORTO.NOMBRE),
                f.get(ENLACE_CORTO.DESTINO_VIGENTE),
                f.get(ENLACE_CORTO.ESTADO),
                f.get(ENLACE_CORTO.VENCE_EN),
                f.get(ENLACE_CORTO.VERSION),
                f.get(ENLACE_CORTO.CREADO_POR),
                f.get(ENLACE_CORTO.CREADO_EN),
                f.get(ENLACE_CORTO.ACTUALIZADO_EN),
                Optional.ofNullable(f.get(ENLACE_CORTO.SIN_APP)).orElse(Enlace.WEB),
                pendiente);
    }
}
