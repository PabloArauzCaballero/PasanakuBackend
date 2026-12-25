package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.dominio.SaldoDeLaObligacion;
import bo.aportaya.aportes.infraestructura.AuditoriaRepositorio;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.PagoEnProcesoRepositorio;
import bo.aportaya.aportes.infraestructura.PagoRepositorio;
import bo.aportaya.aportes.infraestructura.ReversaDePagoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * P-22 (decision de Pablo, 2026-12-02) · cuando CU-14 reversa la transaccion de billetera de un aporte, la cuota que ese
 * aporte habia dejado {@code PAGADO} VUELVE a {@code PENDIENTE}, o a {@code EN_MORA} si su fin de gracia ya paso.
 *
 * <p>La reversa es de {@code nucleo-financiero}: en SU transaccion mueve la billetera y escribe el contra-asiento del mayor
 * (B-47). Aca no se escribe ningun asiento (este servicio no es dueno del mayor; el libro es append-only). Lo que falta es
 * la tercera fuente, la obligacion, que es de {@code aportes}: se converge consumiendo
 * {@code nucleo_financiero.transaccion_reversada} (regla 98.1, sin leer la base ajena). Misma transicion y mismas garantias
 * que {@link CU21CompensarAporte}:
 *
 * <ul>
 *   <li><b>Una sola vez por evento</b> y <b>una sola vez por transaccion reversada</b> (aunque el productor la publique con
 *       otro {@code event_id}): las dos marcas {@code evento_consumido} van en la MISMA transaccion que el cambio.
 *   <li><b>Precondicion en la escritura</b>: el pago pasa a {@code REVERSADO} solo si seguia {@code ACREDITADO}, con el
 *       candado de la obligacion tomado antes de elegirlo.
 *   <li><b>No se revierte lo ya tocado por otro camino</b>: un pago con reembolsos queda para una persona.
 * </ul>
 */
@Service
public class CU14RevertirAporte {

    /** Quien consume, para la marca por evento. */
    public static final String CONSUMIDOR = "aportes.transacciones-reversadas";

    /**
     * Marca por transaccion original: el mismo reverso con otro {@code event_id} no revierte dos veces. Se escribe SOLO
     * cuando la reversa se aplica (R8-24).
     */
    static final String CONSUMIDOR_POR_ORIGINAL = "aportes.transacciones-reversadas.original";

    /** R8-24 · una sola fila de bitacora por original no aplicada, aunque llegue con otro {@code event_id}. */
    static final String CONSUMIDOR_NO_APLICADA = "aportes.transacciones-reversadas.no-aplicada";

    /** R8-24 · como se busca en {@code comun.bitacora_evento} lo que operaciones tiene que resolver a mano. */
    public static final String ENTIDAD_NO_APLICADA = "transaccion_reversada";

    /** El origen que {@code nucleo} pone a la transaccion de un aporte (pacto, campo {@code origenTipo}). */
    public static final String ORIGEN_APORTE = "OBLIGACION_APORTE";

    /** El identificador de proceso del actor Sistema; no es una persona ni una fila de usuario. */
    private static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-00000000a5e4");

    public enum Resultado {
        REVERTIDO,
        DUPLICADO,
        YA_REVERTIDO,
        NO_ES_UN_APORTE,
        OBLIGACION_INEXISTENTE,
        SIN_PAGO_QUE_COINCIDA,
        NO_REVERTIBLE
    }

    /** Lo que {@code transaccion_reversada} trae, ya con tipos: el borde con Kafka valida y convierte. */
    public record TransaccionReversada(
            UUID eventoId,
            UUID correlationId,
            UUID transaccionOriginalId,
            String origenTipo,
            UUID origenId,
            Dinero monto) {}

    public record Salida(Resultado resultado, Optional<UUID> pagoId, Optional<String> estadoDeLaObligacion) {}

    private final Datos datos;
    private final PagoRepositorio pagos;
    private final ReversaDePagoRepositorio reversas;
    private final ObligacionRepositorio obligaciones;
    private final Consumidos consumidos;
    private final AuditoriaRepositorio auditoria;
    private final Outbox outbox;
    private final MoraDeCuotasVencidas mora;
    private final Reloj reloj;
    private final PagoEnProcesoRepositorio enProceso = new PagoEnProcesoRepositorio();

    public CU14RevertirAporte(
            Datos datos,
            PagoRepositorio pagos,
            ReversaDePagoRepositorio reversas,
            ObligacionRepositorio obligaciones,
            Consumidos consumidos,
            AuditoriaRepositorio auditoria,
            Outbox outbox,
            MoraDeCuotasVencidas mora,
            Reloj reloj) {
        this.datos = datos;
        this.pagos = pagos;
        this.reversas = reversas;
        this.obligaciones = obligaciones;
        this.consumidos = consumidos;
        this.auditoria = auditoria;
        this.outbox = outbox;
        this.mora = mora;
        this.reloj = reloj;
    }

    @Transactional
    public Salida procesar(TransaccionReversada e) {
        ContextoSesion ctx =
                ContextoSesion.deSistema(PROCESO, new Traza(e.correlationId().toString()));
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ctx, dsl -> {
            if (!consumidos.registrar(dsl, e.eventoId(), CONSUMIDOR)) {
                return sinEfecto(Resultado.DUPLICADO);
            }
            if (!ORIGEN_APORTE.equals(e.origenTipo())) {
                // Casi ningun reverso es de un aporte (recargas, retiros, transferencias): pasan sin escribir nada.
                return sinEfecto(Resultado.NO_ES_UN_APORTE);
            }
            // El candado de la obligacion serializa contra un cobro, un reembolso, una compensacion u otra reversa.
            var obligacion = obligaciones.bloquear(dsl, e.origenId());
            if (obligacion.isEmpty()) {
                return noAplicada(dsl, e, Resultado.OBLIGACION_INEXISTENTE, Optional.empty(), ahora);
            }
            // R8-24 · la marca por original se LEE aca (bajo el candado) y se ESCRIBE solo si la reversa se aplica: un
            // reverso que no se aplica no queda sellado. R8-28 · el destrabe es MANUAL: no hay caso de uso de
            // reproceso;
            // solo un evento con otro eventoId de la misma original lo reaplica (nucleo emite uno por reversa).
            if (reversas.originalYaAplicada(dsl, porOriginal(e.transaccionOriginalId()), CONSUMIDOR_POR_ORIGINAL)) {
                return sinEfecto(Resultado.YA_REVERTIDO);
            }
            var pagoId = reversas.vigenteDeImporte(dsl, obligacion.get().id(), e.monto());
            if (pagoId.isEmpty() && enProceso.hayEn(dsl, obligacion.get().id())) {
                // El reverso llego antes que la confirmacion del debito (temas distintos, sin orden entre si): se
                // reintenta.
                throw new IllegalStateException("P-22: el pago de la obligacion todavia no se confirmo; se reintenta");
            }
            if (pagoId.isEmpty()) {
                // El sobre afirma un aporte que aca no esta en pie (otro importe, otra moneda, o ya compensado): no se
                // adivina cual tocar. Queda registrado para operaciones (R8-24).
                return noAplicada(dsl, e, Resultado.SIN_PAGO_QUE_COINCIDA, Optional.empty(), ahora);
            }
            boolean conReembolsos =
                    !pagos.reembolsadoDe(dsl, pagoId.get(), e.monto().moneda()).esCero();
            if (conReembolsos) {
                return noAplicada(dsl, e, Resultado.NO_REVERTIBLE, pagoId, ahora);
            }
            if (!consumidos.registrar(dsl, porOriginal(e.transaccionOriginalId()), CONSUMIDOR_POR_ORIGINAL)
                    || !reversas.reversar(dsl, pagoId.get(), e.transaccionOriginalId())) {
                // Con el candado tomado y la lectura previa esto no ocurre en el camino normal; si ocurre, nada queda a
                // medias: se aborta la transaccion entera y el evento se reintenta.
                throw new IllegalStateException(
                        "P-22: la original " + e.transaccionOriginalId() + " cambio bajo el candado; reversa abortada");
            }

            var o = obligacion.get();
            var saldoDespues = new SaldoDeLaObligacion.Estado(
                    o.saldo().esperado(),
                    o.saldo().pagado().menos(e.monto()),
                    o.saldo().condonado(),
                    o.saldo().cubiertoPorGarantia());
            String estadoSinMora = SaldoDeLaObligacion.estadoSinMora(saldoDespues);
            if (!reversas.revertirPagoSiSigue(dsl, o.id(), e.monto(), estadoSinMora, o.version())) {
                // Con el candado tomado esto no ocurre en el camino normal; si ocurre, nada se escribe a medias: se
                // aborta la transaccion (pago,
                // marcas y cuota) y el evento se reintenta.
                throw new IllegalStateException(
                        "P-22: la obligacion " + o.id() + " cambio despues del candado; reversa abortada");
            }

            // R19-07 · si la gracia ya vencio, la cuota vuelve a EN_MORA por el unico punto que avisa (una vez por
            // cuota).
            String estadoNuevo = mora.alMoverElSaldo(
                    dsl, o.id(), estadoSinMora, MoraDeCuotasVencidas.POR_REVERSA, e.correlationId());

            // Rastro append-only de una correccion automatica sobre dinero (regla 90.2.7): sin actor persona.
            auditoria.registrar(
                    dsl,
                    "pago",
                    pagoId.get(),
                    "CAMBIO_ESTADO",
                    null,
                    "SISTEMA",
                    e.correlationId(),
                    "{\"estado\":\"ACREDITADO\"}",
                    "{\"estado\":\"REVERSADO\",\"obligacionId\":\"%s\",\"transaccionOriginalId\":\"%s\"}"
                            .formatted(o.id(), e.transaccionOriginalId()),
                    "Reversa CU-14 de la billetera (P-22)",
                    ahora);
            // R8-25 · el hecho sale por outbox en la MISMA transaccion (como aporte_compensado): la cuota volvio a
            // deberse.
            // notificaciones le avisa a quien pago; si el recargo espera ese aviso sigue siendo DECISION_REQUIRED
            // (Pablo).
            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "aportes.aporte_revertido",
                            "obligacion_aporte",
                            o.id(),
                            Map.of(
                                    "pagoId", pagoId.get().toString(),
                                    "obligacionId", o.id().toString(),
                                    "transaccionOriginalId",
                                            e.transaccionOriginalId().toString(),
                                    "monto", e.monto().toString(),
                                    "moneda", e.monto().moneda().name(),
                                    "estadoDeLaObligacion", estadoNuevo,
                                    "canal", reversas.canalDe(dsl, pagoId.get()),
                                    "usuarioId",
                                            pagos.quienPago(dsl, pagoId.get())
                                                    .map(UUID::toString)
                                                    .orElse("")),
                            e.correlationId()));
            return new Salida(Resultado.REVERTIDO, pagoId, Optional.of(estadoNuevo));
        });
    }

    /**
     * R8-24 · la reversa no se aplica: la plata ya volvio a la billetera en {@code nucleo} y la cuota sigue como estaba
     * aca. Las dos fuentes discrepan, asi que queda una fila DURABLE y consultable en la bitacora append-only (en la misma
     * transaccion que la marca del evento), una por original: {@code entidad='transaccion_reversada'},
     * {@code entidad_id=<original>}, {@code accion='RECHAZO'}. Sin importes ni datos de personas: solo identificadores y
     * el motivo; el importe se lee en {@code nucleo} por la original.
     */
    private Salida noAplicada(
            org.jooq.DSLContext dsl, TransaccionReversada e, Resultado r, Optional<UUID> pagoId, OffsetDateTime ahora) {
        if (r == Resultado.NO_REVERTIBLE) {
            // R8-27 · la plata de este pago ya volvio a la billetera: se marca el PAGO (bajo el candado de la
            // obligacion,
            // en esta transaccion) y la ejecucion de cualquier reembolso suyo exige que la marca no exista.
            consumidos.registrar(dsl, pagoId.orElseThrow(), ReversaDePagoRepositorio.MARCA_PAGO_NO_APLICADO);
        }
        if (consumidos.registrar(dsl, porOriginal(e.transaccionOriginalId()), CONSUMIDOR_NO_APLICADA)) {
            auditoria.registrar(
                    dsl,
                    ENTIDAD_NO_APLICADA,
                    e.transaccionOriginalId(),
                    "RECHAZO",
                    null,
                    "SISTEMA",
                    e.correlationId(),
                    null,
                    "{\"resultado\":\"%s\",\"obligacionId\":\"%s\",\"pagoId\":%s,\"eventoId\":\"%s\",\"requiereRevision\":true}"
                            .formatted(
                                    r,
                                    e.origenId(),
                                    pagoId.map(id -> "\"" + id + "\"").orElse("null"),
                                    e.eventoId()),
                    "Reversa CU-14 no aplicada en aportes: la cuota no cambio; la resuelve operaciones (R8-24)",
                    ahora);
        }
        return new Salida(r, pagoId, Optional.empty());
    }

    static UUID porOriginal(UUID transaccionOriginalId) {
        return UUID.nameUUIDFromBytes(
                ("transaccion-reversada:" + transaccionOriginalId).getBytes(StandardCharsets.UTF_8));
    }

    private static Salida sinEfecto(Resultado r) {
        return new Salida(r, Optional.empty(), Optional.empty());
    }
}
