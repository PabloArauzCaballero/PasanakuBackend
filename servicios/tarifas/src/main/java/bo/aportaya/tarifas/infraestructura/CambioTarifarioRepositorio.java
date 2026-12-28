package bo.aportaya.tarifas.infraestructura;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * {@code catalogo.tarifario}, {@code cambio_tarifario} y {@code simulacion_tarifa}.
 *
 * <p>Un tarifario vigente **no se edita** ({@code tg_concepto_tarifa_inmutable}): se
 * publica la version siguiente. Poder decir que se cobraba en una fecha pasada es la
 * unica forma de responder un reclamo de hace seis meses.
 */
@Component
public class CambioTarifarioRepositorio {

    public Optional<Tarifario> ver(DSLContext dsl, UUID id) {
        return dsl.select(
                        DSL.field("id", UUID.class),
                        DSL.field("codigo", String.class),
                        DSL.field("version", Short.class),
                        DSL.field("estado", String.class),
                        DSL.field("moneda_base", String.class),
                        DSL.field("dias_preaviso", Short.class),
                        DSL.field("vigente_desde", OffsetDateTime.class))
                .from(DSL.table(DSL.name("catalogo", "tarifario")))
                .where(DSL.field("id", UUID.class).eq(id))
                .fetchOptional(f -> new Tarifario(
                        f.get("id", UUID.class),
                        f.get("codigo", String.class),
                        f.get("version", Short.class),
                        f.get("estado", String.class),
                        f.get("moneda_base", String.class),
                        f.get("dias_preaviso", Short.class),
                        f.get("vigente_desde", OffsetDateTime.class)));
    }

    /**
     * Toma la version hasta el fin de la transaccion: quien edite sus precios espera, y lo que se decide es lo que entra.
     * Sin tomar la clave: publicar la que sigue la referencia ({@code tarifario_anterior_id}), y con {@code FOR UPDATE}
     * las dos operaciones se esperarian una a la otra.
     */
    public void tomar(DSLContext dsl, UUID id) {
        dsl.fetch("SELECT 1 FROM catalogo.tarifario WHERE id = ? FOR NO KEY UPDATE", id);
    }

    /** La version que ya publico esa clave (regla 91.1.4), si la hay. */
    public Optional<Tarifario> porClave(DSLContext dsl, String clave) {
        return dsl.select(DSL.field("id", UUID.class))
                .from(DSL.table(DSL.name("catalogo", "tarifario")))
                .where(DSL.field("clave_idempotencia", String.class).eq(clave))
                .fetchOptional(f -> f.get("id", UUID.class))
                .flatMap(id -> ver(dsl, id));
    }

    /** A version of the same code newer than {@code version}, if any: the base already has a successor. */
    public Optional<Tarifario> posteriorA(DSLContext dsl, String codigo, int version) {
        return dsl.select(DSL.field("id", UUID.class))
                .from(DSL.table(DSL.name("catalogo", "tarifario")))
                .where(DSL.field("codigo", String.class).eq(codigo))
                .and(DSL.field("version", Short.class).gt((short) version))
                .orderBy(DSL.field("version").desc())
                .limit(1)
                .fetchOptional(f -> f.get("id", UUID.class))
                .flatMap(id -> ver(dsl, id));
    }

    /** Clona el tarifario como version N+1 en BORRADOR. */
    public UUID clonar(DSLContext dsl, Tarifario base, String nombre, int diasPreaviso, OffsetDateTime desde) {
        return clonar(dsl, base, nombre, diasPreaviso, desde, null);
    }

    /** Igual, y lleva la {@code clave} de la peticion: el indice unico parcial {@code uq_tarifario_clave} la ampara. */
    public UUID clonar(
            DSLContext dsl, Tarifario base, String nombre, int diasPreaviso, OffsetDateTime desde, String clave) {
        UUID id = UUID.randomUUID();
        dsl.insertInto(DSL.table(DSL.name("catalogo", "tarifario")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("codigo", String.class), base.codigo())
                .set(DSL.field("version", Short.class), (short) (base.version() + 1))
                .set(DSL.field("nombre", String.class), nombre)
                .set(DSL.field("estado", String.class), "BORRADOR")
                .set(DSL.field("moneda_base", String.class), base.monedaBase())
                .set(DSL.field("vigente_desde", OffsetDateTime.class), desde)
                .set(DSL.field("dias_preaviso", Short.class), (short) diasPreaviso)
                .set(DSL.field("tarifario_anterior_id", UUID.class), base.id())
                .set(DSL.field("clave_idempotencia", String.class), clave)
                .execute();
        new ClonarPreciosDeTarifario().copiar(dsl, base.id(), id);
        return id;
    }

    /**
     * Publica el tarifario: sin {@code publicado_en}, {@code url_publicacion} y
     * {@code hash_documento} la base no lo deja pasar a VIGENTE
     * ({@code ck_tarifario_publicado}). Un tarifario vigente que nadie publico es
     * exactamente lo que la transparencia exige que no pase.
     */
    public void publicar(
            DSLContext dsl, UUID id, String url, String hash, UUID aprobadoPor, String acta, OffsetDateTime ahora) {
        dsl.update(DSL.table(DSL.name("catalogo", "tarifario")))
                .set(DSL.field("publicado_en", OffsetDateTime.class), ahora)
                .set(DSL.field("url_publicacion", String.class), url)
                .set(DSL.field("hash_documento", String.class), hash)
                .set(DSL.field("aprobado_por", UUID.class), aprobadoPor)
                .set(DSL.field("acta_aprobacion", String.class), acta)
                .where(DSL.field("id", UUID.class).eq(id))
                .execute();
    }

    /** Si el control de la base (R-TAR-08) lo rechaza, sale con el mismo AP-CU34-01 que da el servicio. */
    public boolean cambiarEstado(DSLContext dsl, UUID id, String desde, String hacia) {
        try {
            return dsl.update(DSL.table(DSL.name("catalogo", "tarifario")))
                            .set(DSL.field("estado", String.class), hacia)
                            .where(DSL.field("id", UUID.class)
                                    .eq(id)
                                    .and(DSL.field("estado", String.class).eq(desde)))
                            .execute()
                    == 1;
        } catch (RuntimeException e) {
            if (String.valueOf(e.getMessage()).contains("R-TAR-08")) {
                throw new ErrorDeNegocio(CodigoError.de(34, 1), "Esta version todavia no puede entrar en vigencia.");
            }
            throw e;
        }
    }

    /** La version de ese codigo que hoy rige; no siempre es la anterior de la que va a entrar. */
    public Optional<Tarifario> vigenteDe(DSLContext dsl, String codigo) {
        return dsl.select(DSL.field("id", UUID.class))
                .from(DSL.table(DSL.name("catalogo", "tarifario")))
                .where(DSL.field("codigo", String.class).eq(codigo))
                .and(DSL.field("estado", String.class).eq("VIGENTE"))
                .orderBy(DSL.field("version").desc())
                .limit(1)
                .fetchOptional(f -> f.get("id", UUID.class))
                .flatMap(id -> ver(dsl, id));
    }

    /**
     * Lo que la version que rige cotiza y la nueva no, en algun importe: desde la condicion 98 esas operaciones se
     * rechazarian. Cuenta tambien el escalonado al que le falta un tramo.
     */
    public List<String> operacionesQuePierde(DSLContext dsl, UUID vigenteId, UUID nuevoId) {
        return dsl.fetch(
                        """
                        SELECT h.codigo
                          FROM tarifas.fn_tar_sin_precio(tarifas.fn_tar_foto(?), tarifas.fn_tar_foto(?), now()) AS p (hecho)
                          JOIN tarifas.catalogo_hecho_generador h ON h.id = p.hecho AND h.activo
                         ORDER BY h.codigo
                        """,
                        vigenteId,
                        nuevoId)
                .getValues(0, String.class);
    }

    /** R-TAR-08: por que la version no puede entrar, si no puede. Es la misma funcion y la misma hora con que decide el trigger. */
    public Optional<String> faltaAviso(DSLContext dsl, UUID nuevoId) {
        return Optional.ofNullable(dsl.fetchOne("SELECT tarifas.fn_tar_falta_aviso(?, now())", nuevoId)
                .get(0, String.class));
    }

    /** Quien lo publico (R-TAR-30): es a quien se compara con quien quiere ponerlo en vigencia. */
    public UUID publicadoPor(DSLContext dsl, UUID id) {
        return dsl.select(DSL.field("aprobado_por", UUID.class))
                .from(DSL.table(DSL.name("catalogo", "tarifario")))
                .where(DSL.field("id", UUID.class).eq(id))
                .fetchOne(0, UUID.class);
    }

    /** Pasa a VIGENTE y anota quien lo hizo, en la misma escritura (R-TAR-30). */
    public boolean ponerVigente(DSLContext dsl, UUID id, String desde, UUID persona) {
        return dsl.update(DSL.table(DSL.name("catalogo", "tarifario")))
                        .set(DSL.field("estado", String.class), "VIGENTE")
                        .set(DSL.field("puesto_vigente_por", UUID.class), persona)
                        .where(DSL.field("id", UUID.class)
                                .eq(id)
                                .and(DSL.field("estado", String.class).eq(desde)))
                        .execute()
                == 1;
    }

    /** Cierra la vigencia del anterior: sin esto, el EXCLUDE de R-TAR-01 rechaza el nuevo. */
    public void sustituir(DSLContext dsl, UUID id, OffsetDateTime hasta) {
        dsl.update(DSL.table(DSL.name("catalogo", "tarifario")))
                .set(DSL.field("estado", String.class), "SUSTITUIDO")
                .set(DSL.field("vigente_hasta", OffsetDateTime.class), hasta)
                .where(DSL.field("id", UUID.class).eq(id))
                .execute();
    }

    public UUID registrarCambio(
            DSLContext dsl,
            UUID anteriorId,
            UUID nuevoId,
            UUID aprobadoPor,
            String tipoCambio,
            boolean requierePreaviso,
            int diasPreaviso,
            boolean permiteRescision) {

        UUID id = UUID.randomUUID();
        dsl.insertInto(DSL.table(DSL.name("tarifas", "cambio_tarifario")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("tarifario_anterior_id", UUID.class), anteriorId)
                .set(DSL.field("tarifario_nuevo_id", UUID.class), nuevoId)
                .set(DSL.field("aprobado_por", UUID.class), aprobadoPor)
                .set(DSL.field("tipo_cambio", String.class), tipoCambio)
                .set(DSL.field("requiere_preaviso", Boolean.class), requierePreaviso)
                .set(DSL.field("dias_preaviso", Short.class), (short) diasPreaviso)
                .set(DSL.field("usuarios_notificados", Integer.class), 0)
                .set(DSL.field("permite_rescision_sin_costo", Boolean.class), permiteRescision)
                .execute();
        return id;
    }

    /** Anota el aviso: la fecha se GUARDA, y es contra ella que corre el preaviso. */
    public void anotarAviso(DSLContext dsl, UUID cambioId, String canal, int notificados, OffsetDateTime ahora) {
        dsl.update(DSL.table(DSL.name("tarifas", "cambio_tarifario")))
                .set(DSL.field("fecha_aviso", OffsetDateTime.class), ahora)
                .set(DSL.field("canal_aviso", String.class), canal)
                .set(DSL.field("usuarios_notificados", Integer.class), notificados)
                .set(DSL.field("publicado_en", OffsetDateTime.class), ahora)
                .where(DSL.field("id", UUID.class).eq(cambioId))
                .execute();
    }

    /** Publicado y todavia sin avisar: la fecha del aviso la pone {@link #anotarAviso} cuando consta que la gente lo tiene. */
    public void anotarPublicacion(DSLContext dsl, UUID cambioId, String canal, OffsetDateTime ahora) {
        dsl.update(DSL.table(DSL.name("tarifas", "cambio_tarifario")))
                .set(DSL.field("canal_aviso", String.class), canal)
                .set(DSL.field("publicado_en", OffsetDateTime.class), ahora)
                .where(DSL.field("id", UUID.class).eq(cambioId))
                .execute();
    }

    /** {@code false} si ya tenia fecha: un segundo aviso no mueve el preaviso. */
    public boolean anotarAvisoGuardado(DSLContext dsl, UUID cambioId, int notificados, OffsetDateTime guardadoEn) {
        return dsl.update(DSL.table(DSL.name("tarifas", "cambio_tarifario")))
                        .set(DSL.field("fecha_aviso", OffsetDateTime.class), guardadoEn)
                        .set(DSL.field("usuarios_notificados", Integer.class), notificados)
                        .where(DSL.field("id", UUID.class).eq(cambioId))
                        .and(DSL.field("fecha_aviso").isNull())
                        .execute()
                == 1;
    }

    /** Solo para mas tarde: la gente ya leyo una fecha y no puede encontrarse el precio nuevo antes. */
    public void correrVigencia(DSLContext dsl, UUID tarifarioId, OffsetDateTime desde) {
        dsl.update(DSL.table(DSL.name("catalogo", "tarifario")))
                .set(DSL.field("vigente_desde", OffsetDateTime.class), desde)
                .where(DSL.field("id", UUID.class).eq(tarifarioId))
                .and(DSL.field("estado", String.class).eq("EN_PREAVISO"))
                .and(DSL.field("vigente_desde", OffsetDateTime.class).lt(desde))
                .execute();
    }

    public Optional<Cambio> cambioDe(DSLContext dsl, UUID tarifarioNuevoId) {
        return dsl.select(
                        DSL.field("id", UUID.class),
                        DSL.field("tipo_cambio", String.class),
                        DSL.field("requiere_preaviso", Boolean.class),
                        DSL.field("dias_preaviso", Short.class),
                        DSL.field("fecha_aviso", OffsetDateTime.class),
                        DSL.field("publicado_en", OffsetDateTime.class))
                .from(DSL.table(DSL.name("tarifas", "cambio_tarifario")))
                .where(DSL.field("tarifario_nuevo_id", UUID.class).eq(tarifarioNuevoId))
                .fetchOptional(f -> new Cambio(
                        f.get("id", UUID.class),
                        f.get("tipo_cambio", String.class),
                        f.get("requiere_preaviso", Boolean.class),
                        f.get("dias_preaviso", Short.class),
                        f.get("fecha_aviso", OffsetDateTime.class),
                        f.get("publicado_en", OffsetDateTime.class)));
    }

    public UUID guardarSimulacion(
            DSLContext dsl,
            UUID tarifarioId,
            UUID ejecutadaPor,
            String escenario,
            String resultado,
            BigDecimal deltaIngreso,
            int usuariosImpactados,
            OffsetDateTime ahora) {
        return new GuardarSimulacionDeTarifa()
                .guardar(dsl, tarifarioId, ejecutadaPor, escenario, resultado, deltaIngreso, usuariosImpactados, ahora);
    }

    public record Tarifario(
            UUID id,
            String codigo,
            short version,
            String estado,
            String monedaBase,
            short diasPreaviso,
            OffsetDateTime vigenteDesde) {}

    public record Cambio(
            UUID id,
            String tipoCambio,
            boolean requierePreaviso,
            short diasPreaviso,
            OffsetDateTime fechaAviso,
            OffsetDateTime publicadoEn) {}
}
