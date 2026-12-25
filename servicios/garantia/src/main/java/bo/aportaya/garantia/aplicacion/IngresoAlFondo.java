package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.infraestructura.FondoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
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
 */
@Service
public class IngresoAlFondo {

    public static final String CONSUMIDOR = "garantia.aportes-aplicados";

    public static final String CONSUMIDOR_REVERSOS = "garantia.transacciones-reversadas";

    /**
     * La marca por TRANSACCION (no por evento) que ordena un recargo y su reverso: llegan por dos topicos con grupos de
     * consumo distintos, sin orden garantizado. El que llega primero la toma; el indice unico serializa a los dos.
     */
    public static final String MARCA_DEL_RECARGO = "garantia.recargo-o-su-reverso";

    /** El identificador de proceso del actor Sistema; no es una persona ni una fila de usuario. */
    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-0000000000f0");

    public enum Resultado {
        ANOTADO,
        DUPLICADO,
        NO_ES_DEL_FONDO,
        REVERTIDO,
        /** El reverso de esta transaccion ya se habia visto: el recargo no entra al fondo. */
        REVERSADO_ANTES
    }

    /** Lo que {@code nucleo_financiero.transaccion_reversada} trae: la original y su espejo. */
    public record TransaccionReversada(
            UUID eventoId, UUID correlationId, UUID transaccionOriginalId, UUID transaccionReversoId) {}

    /** Lo que {@code nucleo_financiero.aporte_aplicado} trae, ya con tipos: el borde con Kafka valida y convierte. */
    public record AporteAplicado(
            UUID eventoId, UUID correlationId, UUID transaccionId, UUID grupoId, Dinero monto, String destino) {}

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

    /** La del reverso: la transaccion espejo, unica por original ({@code uq_reverso_original}). */
    static String claveDelReverso(UUID transaccionReversoId) {
        return "AJUSTE_CONTABLE|REVERSO_TRANSACCION|" + transaccionReversoId;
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
            if (!consumidos.registrar(dsl, e.eventoId(), CONSUMIDOR)) {
                return Resultado.DUPLICADO;
            }
            if (!consumidos.registrar(dsl, e.transaccionId(), MARCA_DEL_RECARGO)) {
                // O el mismo recargo por otro evento, o su reverso ya paso: en ninguno de los dos casos entra plata.
                return fondos.recargoAnotado(dsl, e.transaccionId()).isPresent()
                        ? Resultado.DUPLICADO
                        : Resultado.REVERSADO_ANTES;
            }
            UUID fondoId = fondos.delGrupo(dsl, e.grupoId())
                    .orElseThrow(() -> new IllegalStateException(
                            "El grupo " + e.grupoId() + " no tiene fondo de garantia: el ingreso queda pendiente."))
                    .id();
            var fondo = fondos.bloquear(dsl, fondoId).orElseThrow();
            if (fondo.moneda() != e.monto().moneda()) {
                throw new ErrorDeDominio("El ingreso viene en " + e.monto().moneda() + " y el fondo es en "
                        + fondo.moneda() + ": no se suma sin tipo de cambio (regla 91.1.2).");
            }
            Dinero saldoDespues = fondo.saldoDisponible().mas(e.monto());
            OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
            // B-02 · R-GAR-14: el movimiento va PRIMERO. Su clave es la transaccion de billetera, no el evento: si el
            // mismo recargo llega con otro eventoId (republicacion del outbox), el INSERT no escribe y el saldo no se
            // toca. Moverlo antes dejaria la cabecera sumada dos veces sin movimiento que la explique.
            var movimiento = fondos.registrarMovimiento(
                    dsl,
                    fondo.id(),
                    "RECARGO_MORA",
                    e.monto(),
                    saldoDespues,
                    "TRANSACCION_BILLETERA",
                    e.transaccionId(),
                    "Recargo por mora cobrado",
                    null,
                    claveDelRecargo(e.transaccionId()),
                    ahora);
            if (movimiento.isEmpty()) {
                return Resultado.DUPLICADO;
            }
            if (!fondos.moverSaldo(dsl, fondo.id(), e.monto(), Dinero.cero(fondo.moneda()), fondo.version())) {
                // Imposible con el candado de arriba; si pasa, que se reintente entero y no a medias.
                throw new IllegalStateException("El fondo " + fondo.id() + " cambio de version bajo candado.");
            }
            return Resultado.ANOTADO;
        });
    }

    /**
     * H1.S2.M4 · el reverso (CU-14) de un recargo ya anotado le devuelve la plata al participante desde la billetera del
     * fondo; aca el fondo la descuenta con un {@code AJUSTE_CONTABLE} que referencia el reverso. Un reverso de otra
     * cosa —la gran mayoria— no encuentra recargo anotado y no toca ningun fondo: solo deja la marca de la transaccion,
     * por si el recargo todavia esta en camino.
     */
    @Transactional
    public Resultado revertir(TransaccionReversada e) {
        ContextoSesion ctx =
                ContextoSesion.deSistema(PROCESO, new Traza(e.correlationId().toString()));
        return datos.conContexto(ctx, dsl -> {
            // Antes de buscar: si el recargo todavia no se anoto, que no se anote despues (y si se esta anotando en
            // este
            // momento, este INSERT espera a que termine y la busqueda de abajo ya lo ve).
            consumidos.registrar(dsl, e.transaccionOriginalId(), MARCA_DEL_RECARGO);
            var anotado = fondos.recargoAnotado(dsl, e.transaccionOriginalId());
            if (anotado.isEmpty()) {
                return Resultado.NO_ES_DEL_FONDO;
            }
            if (!consumidos.registrar(dsl, e.eventoId(), CONSUMIDOR_REVERSOS)) {
                return Resultado.DUPLICADO;
            }
            var fondo = fondos.bloquear(dsl, anotado.get().fondoId()).orElseThrow();
            Dinero monto = Dinero.de(anotado.get().monto(), fondo.moneda());
            Dinero saldoDespues = fondo.saldoDisponible().menos(monto);
            // B-02 · R-GAR-14: igual que al anotar, el movimiento primero y con la clave del reverso.
            var movimiento = fondos.registrarMovimiento(
                    dsl,
                    fondo.id(),
                    "AJUSTE_CONTABLE",
                    monto,
                    saldoDespues,
                    "REVERSO_TRANSACCION",
                    e.transaccionReversoId(),
                    "Reverso de un recargo por mora",
                    null,
                    claveDelReverso(e.transaccionReversoId()),
                    reloj.ahora().atOffset(ZoneOffset.UTC));
            if (movimiento.isEmpty()) {
                return Resultado.DUPLICADO;
            }
            if (!fondos.moverSaldo(
                    dsl,
                    fondo.id(),
                    Dinero.cero(fondo.moneda()).menos(monto),
                    Dinero.cero(fondo.moneda()),
                    fondo.version())) {
                throw new IllegalStateException("El fondo " + fondo.id() + " cambio de version bajo candado.");
            }
            return Resultado.REVERTIDO;
        });
    }
}
