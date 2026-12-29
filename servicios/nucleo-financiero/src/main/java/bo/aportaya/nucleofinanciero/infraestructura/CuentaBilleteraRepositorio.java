package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * {@code cuenta_billetera}: el saldo, su estado y su nivel.
 *
 * <p>El saldo **no se guarda como verdad**: se deriva del libro append-only y las columnas son un cache que la base
 * recalcula. Por eso aca no hay ningun metodo que sume o reste saldo — quien mueve plata escribe movimientos, y el saldo
 * sale de ellos. Un {@code UPDATE saldo = saldo + x} seria una cifra que nadie puede reconstruir despues.
 *
 * <p><b>H2.S1.M5 · la cache no autoriza nada.</b> {@code disponible} y {@code retenido} que
 * devuelve este repositorio se calculan desde el LIBRO ({@code movimiento_billetera} y las retenciones vigentes), no se
 * leen de las columnas {@code saldo_*}. Si la cache quedo atrasada o alguien la toco, una decision de dinero (retener,
 * transferir, retirar) se toma igual contra lo que dice el libro. La columna se sigue leyendo solo para detectar la
 * discrepancia, no para decidir.
 */
@Component
public class CuentaBilleteraRepositorio {

    /** D9: los titulares (personas) de las cuentas dadas, sin repetir: a quien se le deja el rastro de un listado. */
    public java.util.List<UUID> titularesDe(DSLContext dsl, java.util.Collection<UUID> ids) {
        var usuario = DSL.field("usuario_id", UUID.class);
        return dsl.selectDistinct(usuario)
                .from(DSL.table(DSL.name("nucleo_financiero", "cuenta_billetera")))
                .where(DSL.field("id", UUID.class).in(ids), usuario.isNotNull())
                .fetch(0, UUID.class);
    }

    /**
     * La cuenta, **bloqueada** para la operacion: {@code FOR UPDATE} y no una lectura suelta: dos operaciones sobre la misma billetera tienen que serializarse, o
     * las dos leen el mismo saldo y las dos pasan.
     */
    public Optional<Cuenta> bloquear(DSLContext dsl, UUID cuentaId) {
        Record fila = dsl.select(
                        DSL.field("id", UUID.class),
                        DSL.field("usuario_id", UUID.class),
                        DSL.field("moneda", String.class),
                        DSL.field("estado", String.class),
                        DSL.field("nivel_debida_diligencia", String.class),
                        DSL.field("permite_saldo_negativo", Boolean.class),
                        DSL.field("version", Integer.class))
                .from(DSL.table(DSL.name("nucleo_financiero", "cuenta_billetera")))
                .where(DSL.field("id", UUID.class).eq(cuentaId))
                .forUpdate()
                .fetchOne();
        return Optional.ofNullable(fila).map(f -> mapear(dsl, f));
    }

    /**
     * La cuenta {@code USUARIO} activa de una persona en esa moneda, vista con la sesion de quien pregunta.
     * Vacio si no hay ninguna o hay mas de una: no se elige por la persona.
     */
    public Optional<UUID> operativaDe(DSLContext dsl, UUID usuarioId, Moneda moneda) {
        var ids = dsl.select(DSL.field("id", UUID.class))
                .from(DSL.table(DSL.name("nucleo_financiero", "cuenta_billetera")))
                .where(DSL.field("tipo", String.class).eq("USUARIO"))
                .and(DSL.field("usuario_id", UUID.class).eq(usuarioId))
                .and(DSL.field("moneda", String.class).eq(moneda.name()))
                .and(DSL.field("estado", String.class).eq("ACTIVA"))
                .fetch(DSL.field("id", UUID.class));
        return ids.size() == 1 ? Optional.of(ids.get(0)) : Optional.empty();
    }

    /** Lectura sin bloqueo, para consultar. Nunca para decidir sobre plata. */
    public Optional<Cuenta> ver(DSLContext dsl, UUID cuentaId) {
        Record fila = dsl.select(
                        DSL.field("id", UUID.class),
                        DSL.field("usuario_id", UUID.class),
                        DSL.field("moneda", String.class),
                        DSL.field("estado", String.class),
                        DSL.field("nivel_debida_diligencia", String.class),
                        DSL.field("permite_saldo_negativo", Boolean.class),
                        DSL.field("version", Integer.class))
                .from(DSL.table(DSL.name("nucleo_financiero", "cuenta_billetera")))
                .where(DSL.field("id", UUID.class).eq(cuentaId))
                .fetchOne();
        return Optional.ofNullable(fila).map(f -> mapear(dsl, f));
    }

    /**
     * Disponible y retenido desde el libro: {@code SUM(movimientos) - SUM(retenciones vigentes)}.
     * Es la misma formula que {@code fn_bil_recalcular_saldos}, evaluada ahora y no cacheada.
     * Se lee con el rol de sistema porque el libro es del sistema; el filtro por cuenta lo pone
     * esta consulta, y a ella solo se llega despues de que la fila de la cuenta fue visible
     * para quien pregunta.
     */
    public static SaldosDelLibro delLibro(DSLContext dsl, UUID cuentaId, Moneda moneda) {
        return Datos.comoSistema(dsl, () -> {
            var signado = DSL.when(
                            DSL.field("sentido", String.class).eq("CREDITO"), DSL.field("monto", BigDecimal.class))
                    .otherwise(DSL.field("monto", BigDecimal.class).neg());
            BigDecimal movimientos = dsl.select(DSL.coalesce(DSL.sum(signado), BigDecimal.ZERO))
                    .from(DSL.table(DSL.name("nucleo_financiero", "movimiento_billetera")))
                    .where(DSL.field("cuenta_billetera_id", UUID.class).eq(cuentaId))
                    .fetchOne(0, BigDecimal.class);
            BigDecimal retenido = dsl.select(
                            DSL.coalesce(DSL.sum(DSL.field("monto", BigDecimal.class)), BigDecimal.ZERO))
                    .from(DSL.table(DSL.name("nucleo_financiero", "retencion_saldo")))
                    .where(DSL.field("cuenta_billetera_id", UUID.class).eq(cuentaId))
                    .and(DSL.field("estado", String.class).eq("VIGENTE"))
                    .fetchOne(0, BigDecimal.class);
            return new SaldosDelLibro(Dinero.de(movimientos.subtract(retenido), moneda), Dinero.de(retenido, moneda));
        });
    }

    /**
     * La politica de billetera vigente para esa moneda (la de vigencia mas reciente que ya empezo), o vacio si no hay.
     * La cuenta de una persona la necesita: sin politica no hay plazo de retencion ni regla P2P (ver
     * {@code RetencionRepositorio} y {@code TransferenciaRepositorio}, que niegan por omision).
     */
    public Optional<UUID> politicaVigente(DSLContext dsl, Moneda moneda) {
        return Optional.ofNullable(dsl.select(DSL.field("id", UUID.class))
                .from(DSL.table(DSL.name("nucleo_financiero", "politica_billetera")))
                .where(DSL.field("moneda", String.class).eq(moneda.name()))
                .and(DSL.field("vigente_desde", java.time.OffsetDateTime.class).le(DSL.currentOffsetDateTime()))
                .orderBy(DSL.field("vigente_desde").desc(), DSL.field("codigo").asc())
                .limit(1)
                .fetchOne(DSL.field("id", UUID.class)));
    }

    /**
     * Abre una cuenta {@code USUARIO} o {@code GRUPO}, en cero. {@code ON CONFLICT DO NOTHING} y no un {@code SELECT}
     * previo: entre el {@code SELECT} y el {@code INSERT} entra el duplicado, y solo el indice unico (R-BIL-04)
     * decide. Devuelve {@code false} si ya habia una (de ese titular y moneda, o con ese numero).
     */
    public boolean abrir(DSLContext dsl, Apertura a) {
        boolean deUsuario = "USUARIO".equals(a.tipo());
        return dsl.insertInto(DSL.table(DSL.name("nucleo_financiero", "cuenta_billetera")))
                        .columns(
                                DSL.field("id"),
                                DSL.field("numero_cuenta"),
                                DSL.field("tipo"),
                                DSL.field("usuario_id"),
                                DSL.field("grupo_id"),
                                DSL.field("politica_billetera_id"),
                                DSL.field("moneda"),
                                DSL.field("estado"),
                                DSL.field("nivel_debida_diligencia"),
                                DSL.field("permite_saldo_negativo"),
                                DSL.field("fecha_apertura"))
                        .values(
                                DSL.val(a.id()),
                                DSL.val(a.numeroDeCuenta()),
                                DSL.val(a.tipo()),
                                DSL.val(deUsuario ? a.titularId() : null, UUID.class),
                                DSL.val(deUsuario ? null : a.titularId(), UUID.class),
                                DSL.val(a.politicaId().orElse(null), UUID.class),
                                DSL.val(a.moneda().name()),
                                DSL.val(a.estado()),
                                DSL.val(a.nivel()),
                                DSL.val(false),
                                DSL.val(a.abiertaEn(), java.time.OffsetDateTime.class))
                        .onConflictDoNothing()
                        .execute()
                == 1;
    }

    /**
     * MKT Ola 2 (R-BIL-34, ADR-065): la cuenta {@code SOCIO_COMERCIAL} viva del socio en esa moneda, abriendola si falta.
     *
     * <p>{@code ON CONFLICT DO NOTHING} contra {@code uq_cuenta_billetera_socio_moneda} y despues se lee: dos pagos
     * simultaneos del mismo socio intentan abrirla a la vez, el segundo espera el indice, no inserta nada y encuentra la
     * del primero. Un {@code SELECT} previo dejaria la ventana en la que los dos ven «no hay» y el saldo del socio se
     * parte en dos cuentas. Se escribe y se lee con el rol de sistema: la cuenta no es de ninguna persona (la autorizacion
     * de quien la consulta la resuelve publicidad por cada pedido, no la politica de fila).
     *
     * <p>Su {@code cuenta_contable_id} es el de {@code OBLIGACION_ALIADOS}: el mayor conserva UNA cuenta de pasivo con
     * aliados y el detalle por socio sale de {@code movimiento_billetera}. Nivel {@code ESTANDAR} (KYB «paquete
     * estandar», D11; ambiguedad A-L2-2 a confirmar con cumplimiento).
     */
    public UUID deSocioAbriendoSiFalta(
            DSLContext dsl,
            UUID socioId,
            Moneda moneda,
            Optional<UUID> politicaId,
            Optional<UUID> cuentaContableId,
            java.time.OffsetDateTime ahora) {
        return Datos.comoSistema(dsl, () -> {
            UUID id = UUID.randomUUID();
            dsl.insertInto(DSL.table(DSL.name("nucleo_financiero", "cuenta_billetera")))
                    .columns(
                            DSL.field("id"),
                            DSL.field("numero_cuenta"),
                            DSL.field("tipo"),
                            DSL.field("socio_comercial_id"),
                            DSL.field("politica_billetera_id"),
                            DSL.field("cuenta_contable_id"),
                            DSL.field("moneda"),
                            DSL.field("estado"),
                            DSL.field("nivel_debida_diligencia"),
                            DSL.field("permite_saldo_negativo"),
                            DSL.field("fecha_apertura"))
                    .values(
                            DSL.val(id),
                            DSL.val("SOC-" + id.toString().replace("-", "").substring(0, 16)),
                            DSL.val("SOCIO_COMERCIAL"),
                            DSL.val(socioId),
                            DSL.val(politicaId.orElse(null), UUID.class),
                            DSL.val(cuentaContableId.orElse(null), UUID.class),
                            DSL.val(moneda.name()),
                            DSL.val("ACTIVA"),
                            DSL.val("ESTANDAR"),
                            DSL.val(false),
                            DSL.val(ahora, java.time.OffsetDateTime.class))
                    .onConflictDoNothing()
                    .execute();
            return deSocio(dsl, socioId, moneda)
                    .orElseThrow(() -> new IllegalStateException("La cuenta del socio no quedo abierta"));
        });
    }

    /** La cuenta {@code SOCIO_COMERCIAL} viva del socio en esa moneda; vacio si todavia no vendio nada liberado. */
    public Optional<UUID> deSocio(DSLContext dsl, UUID socioId, Moneda moneda) {
        return Datos.comoSistema(
                dsl,
                () -> Optional.ofNullable(dsl.select(DSL.field("id", UUID.class))
                        .from(DSL.table(DSL.name("nucleo_financiero", "cuenta_billetera")))
                        .where(DSL.field("tipo", String.class).eq("SOCIO_COMERCIAL"))
                        .and(DSL.field("socio_comercial_id", UUID.class).eq(socioId))
                        .and(DSL.field("moneda", String.class).eq(moneda.name()))
                        .and(DSL.field("estado", String.class).ne("CERRADA"))
                        .fetchOne(DSL.field("id", UUID.class))));
    }

    /** La cuenta del mayor a la que apunta una cuenta de billetera (vacio si no tiene). */
    public Optional<UUID> cuentaContableDe(DSLContext dsl, UUID cuentaId) {
        return Datos.comoSistema(
                dsl,
                () -> Optional.ofNullable(dsl.select(DSL.field("cuenta_contable_id", UUID.class))
                        .from(DSL.table(DSL.name("nucleo_financiero", "cuenta_billetera")))
                        .where(DSL.field("id", UUID.class).eq(cuentaId))
                        .fetchOne(DSL.field("cuenta_contable_id", UUID.class))));
    }

    /** Lo que hace falta para abrir una cuenta; el saldo nace en cero y sin sobregiro. */
    public record Apertura(
            UUID id,
            String numeroDeCuenta,
            String tipo,
            UUID titularId,
            Moneda moneda,
            String estado,
            String nivel,
            Optional<UUID> politicaId,
            java.time.OffsetDateTime abiertaEn) {}

    /** Lo que dice el libro ahora mismo: es lo unico que autoriza un debito. */
    public record SaldosDelLibro(Dinero disponible, Dinero retenido) {}

    private static Cuenta mapear(DSLContext dsl, Record fila) {
        UUID id = fila.get("id", UUID.class);
        SaldosDelLibro libro = delLibro(dsl, id, Moneda.valueOf(fila.get("moneda", String.class)));
        UUID usuarioId = fila.get("usuario_id", UUID.class);
        return new Cuenta(
                id,
                usuarioId,
                libro.disponible().moneda(),
                fila.get("estado", String.class),
                fila.get("nivel_debida_diligencia", String.class),
                libro.disponible(),
                libro.retenido(),
                fila.get("permite_saldo_negativo", Boolean.class),
                fila.get("version", Integer.class),
                SalidasDePersonaRepositorio.habilitadas(dsl, usuarioId),
                SalidasDePersonaRepositorio.cuotaHabilitada(dsl, usuarioId));
    }

    public record Cuenta(
            UUID id,
            UUID usuarioId,
            Moneda moneda,
            String estado,
            String nivelDiligencia,
            Dinero disponible,
            Dinero retenido,
            boolean permiteNegativo,
            int version,
            boolean salidasHabilitadas,
            boolean cuotaHabilitada) {
        /** De quien es la plata, para los eventos (un socio comercial no tiene usuario). */
        public String titularTipo() {
            return usuarioId == null ? "NEGOCIO" : "PERSONA";
        }

        public boolean operativa() {
            return "ACTIVA".equals(estado);
        }
    }
}
