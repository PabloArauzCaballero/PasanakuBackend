package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.infraestructura.FondoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Tableros · H1.S2.M1c — el fondo de garantia se entera de lo que entro a su billetera.
 *
 * <p>{@code nucleo-financiero} mueve el dinero del recargo por mora a la billetera de sistema del fondo y lo publica en
 * {@code aporte_aplicado} con {@code destino = FONDO_GARANTIA}. Aca se anota el ingreso en el fondo DEL GRUPO: un
 * {@code movimiento_fondo} {@code RECARGO_MORA} (append-only) y el saldo disponible. Sin esto el dinero estaria en la
 * billetera pero el fondo no lo podria usar para cubrir a nadie.
 *
 * <p>Idempotente por evento ({@code evento_consumido}): la entrega es al menos una vez. El recargo NO suma a
 * {@code total_aportado}: no es un aporte del participante y no se le devuelve al cerrar el fondo (CU-29 reparte solo
 * {@code APORTE_PERIODICO} y {@code CONSTITUCION}).
 *
 * <p>Un grupo sin fondo propio es un faltante, no un rechazo de negocio: se lanza sin marcar y el reproceso lo aplica
 * cuando el fondo exista (supuesto A6 del plan de tableros, mismo criterio que la apertura de billeteras).
 *
 * <p>El recargo y su reverso llegan por dos temas de Kafka, sin orden entre ellos (R-GAR-19): el reverso que llega primero
 * se guarda, y el recargo lo aplica al anotarse, en la misma transaccion. Los dos caminos se serializan por la transaccion
 * original; sin eso, a la vez, ninguno veria al otro.
 */
@Service
public class IngresoAlFondo {

    public static final String CONSUMIDOR = "garantia.aportes-aplicados";

    public static final String CONSUMIDOR_REVERSOS = "garantia.transacciones-reversadas";

    public static final String CONSUMIDOR_REEMBOLSOS = "garantia.reembolsos-aplicados";

    /** El identificador de proceso del actor Sistema; no es una persona ni una fila de usuario. */
    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-0000000000f0");

    public enum Resultado {
        ANOTADO,
        DUPLICADO,
        NO_ES_DEL_FONDO,
        REVERTIDO,
        REEMBOLSADO,
        /** El reverso llego antes que su recargo (o es de una cuota comun): quedo guardado. */
        EN_ESPERA,
        /** El recargo llego despues que su reverso: se anotaron los dos y el saldo no cambio. */
        ANOTADO_Y_REVERTIDO
    }

    /** El origen que nucleo le pone a la transaccion de un recargo; es el mismo que el de una cuota. */
    static final String ORIGEN_DEL_RECARGO = "OBLIGACION_APORTE";

    /** Lo que {@code nucleo_financiero.transaccion_reversada} trae: la original, su espejo y de que era la original. */
    public record TransaccionReversada(
            UUID eventoId,
            UUID correlationId,
            UUID transaccionOriginalId,
            UUID transaccionReversoId,
            Optional<String> origenTipo) {

        /** Sin {@code origenTipo} (es un campo opcional del pacto) no se descarta: perderlo es perder plata. */
        boolean puedeSerDeUnRecargo() {
            return origenTipo.map(ORIGEN_DEL_RECARGO::equals).orElse(true);
        }
    }

    /** Lo que {@code nucleo_financiero.aporte_aplicado} trae, ya con tipos: el borde con Kafka valida y convierte. */
    public record AporteAplicado(
            UUID eventoId, UUID correlationId, UUID transaccionId, UUID grupoId, Dinero monto, String destino) {}

    /** Lo que {@code nucleo_financiero.reembolso_aplicado} trae: cuanto se devolvio, y el cobro del que salio. */
    public record ReembolsoAplicado(
            UUID eventoId,
            UUID correlationId,
            UUID transaccionOriginalId,
            UUID transaccionDevolucionId,
            UUID grupoId,
            Dinero montoOriginal,
            Dinero monto,
            String destino) {}

    private final Datos datos;
    private final FondoRepositorio fondos;
    private final Reloj reloj;
    private final Consumidos consumidos = new Consumidos("garantia");

    public IngresoAlFondo(Datos datos, FondoRepositorio fondos, Reloj reloj) {
        this.datos = datos;
        this.fondos = fondos;
        this.reloj = reloj;
    }

    /**
     * B-02 · R-GAR-14 · la clave del recargo es la transaccion de billetera que lo cobro: una transaccion, un recargo.
     * No es el id del evento: el mismo recargo republicado con otro {@code eventoId} es el mismo hecho.
     */
    static String claveDelRecargo(UUID transaccionId) {
        return "RECARGO_MORA|TRANSACCION_BILLETERA|" + transaccionId;
    }

    /** La de una devolucion: la transaccion que saco la plata. Un reverso es uno por original; reembolsos puede haber varios. */
    static String claveDelAjuste(Devolucion tipo, UUID transaccionId) {
        return "AJUSTE_CONTABLE|" + tipo.name() + "|" + transaccionId;
    }

    /** Por que camino volvio la plata de un recargo. El nombre es la {@code referencia_tipo} del movimiento. */
    enum Devolucion {
        REVERSO_TRANSACCION("Reverso de un recargo por mora"),
        REEMBOLSO("Reembolso de un recargo por mora");

        private final String descripcion;

        Devolucion(String descripcion) {
            this.descripcion = descripcion;
        }
    }

    @Transactional
    public Resultado anotar(AporteAplicado e) {
        if (!"FONDO_GARANTIA".equals(e.destino())) {
            // Un aporte al pozo del grupo no es asunto del fondo: ni se marca ni se escribe nada.
            return Resultado.NO_ES_DEL_FONDO;
        }
        ContextoSesion ctx =
                ContextoSesion.deSistema(PROCESO, new Traza(e.correlationId().toString()));
        return datos.conContexto(ctx, dsl -> {
            fondos.serializarPorTransaccion(dsl, e.transaccionId());
            if (!consumidos.registrar(dsl, e.eventoId(), CONSUMIDOR)) {
                return Resultado.DUPLICADO;
            }
            return sumar(dsl, e.transaccionId(), e.grupoId(), e.monto());
        });
    }

    /**
     * H1.S2.M4 · el reverso (CU-14) de un recargo ya anotado le devuelve la plata al participante desde la billetera del
     * fondo; aca el fondo la descuenta con un {@code AJUSTE_CONTABLE} que referencia el reverso. Un reverso que no puede
     * ser de un recargo —la gran mayoria— no toca nada. Si podria serlo y el recargo todavia no esta, queda guardado.
     */
    @Transactional
    public Resultado revertir(TransaccionReversada e) {
        if (!e.puedeSerDeUnRecargo()) {
            return Resultado.NO_ES_DEL_FONDO;
        }
        ContextoSesion ctx =
                ContextoSesion.deSistema(PROCESO, new Traza(e.correlationId().toString()));
        return datos.conContexto(ctx, dsl -> {
            fondos.serializarPorTransaccion(dsl, e.transaccionOriginalId());
            var anotado = fondos.recargoAnotado(dsl, e.transaccionOriginalId());
            if (anotado.isEmpty()) {
                fondos.guardarReversoSinRecargo(
                        dsl, e.transaccionOriginalId(), e.transaccionReversoId(), e.correlationId(), ahora());
                return Resultado.EN_ESPERA;
            }
            if (!consumidos.registrar(dsl, e.eventoId(), CONSUMIDOR_REVERSOS)) {
                return Resultado.DUPLICADO;
            }
            var recargo = anotado.get();
            return ajustar(
                            dsl,
                            recargo.fondoId(),
                            recargo.monto(),
                            Devolucion.REVERSO_TRANSACCION,
                            e.transaccionReversoId())
                    ? Resultado.REVERTIDO
                    : Resultado.DUPLICADO;
        });
    }

    /**
     * CU-19 · un reembolso, entero o en parte, de un recargo que entro al fondo. Si el recargo todavia no llego, se suma aca con
     * lo que trae el aviso: es el mismo hecho con la misma clave, asi que cuando llegue el suyo no suma otra vez.
     */
    @Transactional
    public Resultado reembolsar(ReembolsoAplicado e) {
        if (!"FONDO_GARANTIA".equals(e.destino())) {
            return Resultado.NO_ES_DEL_FONDO;
        }
        ContextoSesion ctx =
                ContextoSesion.deSistema(PROCESO, new Traza(e.correlationId().toString()));
        return datos.conContexto(ctx, dsl -> {
            fondos.serializarPorTransaccion(dsl, e.transaccionOriginalId());
            if (!consumidos.registrar(dsl, e.eventoId(), CONSUMIDOR_REEMBOLSOS)) {
                return Resultado.DUPLICADO;
            }
            sumar(dsl, e.transaccionOriginalId(), e.grupoId(), e.montoOriginal());
            UUID fondoId = fondos.recargoAnotado(dsl, e.transaccionOriginalId())
                    .orElseThrow()
                    .fondoId();
            return ajustar(dsl, fondoId, e.monto().monto(), Devolucion.REEMBOLSO, e.transaccionDevolucionId())
                    ? Resultado.REEMBOLSADO
                    : Resultado.DUPLICADO;
        });
    }

    /** Suma un recargo cobrado al fondo de su grupo. {@code DUPLICADO} si esa transaccion ya estaba sumada: no toca nada. */
    private Resultado sumar(DSLContext dsl, UUID transaccionId, UUID grupoId, Dinero monto) {
        UUID fondoId = fondos.delGrupo(dsl, grupoId)
                .orElseThrow(() -> new IllegalStateException(
                        "El grupo " + grupoId + " no tiene fondo de garantia: el ingreso queda pendiente."))
                .id();
        var fondo = fondos.bloquear(dsl, fondoId).orElseThrow();
        if (fondo.moneda() != monto.moneda()) {
            throw new ErrorDeDominio("El ingreso viene en " + monto.moneda() + " y el fondo es en " + fondo.moneda()
                    + ": no se suma sin tipo de cambio (regla 91.1.2).");
        }
        Dinero saldoDespues = fondo.saldoDisponible().mas(monto);
        // B-02 · R-GAR-14: el movimiento va PRIMERO. Su clave es la transaccion de billetera, no el evento: si el
        // mismo recargo llega con otro eventoId (republicacion del outbox), el INSERT no escribe y el saldo no se
        // toca. Moverlo antes dejaria la cabecera sumada dos veces sin movimiento que la explique.
        var movimiento = fondos.registrarMovimiento(
                dsl,
                fondo.id(),
                "RECARGO_MORA",
                monto,
                saldoDespues,
                "TRANSACCION_BILLETERA",
                transaccionId,
                "Recargo por mora cobrado",
                null,
                claveDelRecargo(transaccionId),
                ahora());
        if (movimiento.isEmpty()) {
            return Resultado.DUPLICADO;
        }
        if (!fondos.moverSaldo(dsl, fondo.id(), monto, Dinero.cero(fondo.moneda()), fondo.version())) {
            // Imposible con el candado de arriba; si pasa, que se reintente entero y no a medias.
            throw new IllegalStateException("El fondo " + fondo.id() + " cambio de version bajo candado.");
        }
        var reversoPrevio = fondos.reversoSinRecargo(dsl, transaccionId);
        if (reversoPrevio.isPresent()) {
            ajustar(dsl, fondo.id(), monto.monto(), Devolucion.REVERSO_TRANSACCION, reversoPrevio.get());
            return Resultado.ANOTADO_Y_REVERTIDO;
        }
        return Resultado.ANOTADO;
    }

    /** Descuenta del fondo lo devuelto de un recargo. {@code false} si esa devolucion ya estaba descontada: no toca nada. */
    private boolean ajustar(DSLContext dsl, UUID fondoId, BigDecimal importe, Devolucion tipo, UUID transaccionId) {
        var fondo = fondos.bloquear(dsl, fondoId).orElseThrow();
        Dinero monto = Dinero.de(importe, fondo.moneda());
        // B-02 · R-GAR-14: igual que al anotar, el movimiento primero y con la clave del reverso.
        var movimiento = fondos.registrarMovimiento(
                dsl,
                fondo.id(),
                "AJUSTE_CONTABLE",
                monto,
                fondo.saldoDisponible().menos(monto),
                tipo.name(),
                transaccionId,
                tipo.descripcion,
                null,
                claveDelAjuste(tipo, transaccionId),
                ahora());
        if (movimiento.isEmpty()) {
            return false;
        }
        Dinero cero = Dinero.cero(fondo.moneda());
        if (!fondos.moverSaldo(dsl, fondo.id(), cero.menos(monto), cero, fondo.version())) {
            throw new IllegalStateException("El fondo " + fondo.id() + " cambio de version bajo candado.");
        }
        return true;
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }
}
