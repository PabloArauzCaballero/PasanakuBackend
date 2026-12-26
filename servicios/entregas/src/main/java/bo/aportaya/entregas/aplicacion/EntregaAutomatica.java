package bo.aportaya.entregas.aplicacion;

import bo.aportaya.entregas.aplicacion.PasosDeEntregaAutomatica.Pendiente;
import bo.aportaya.entregas.dominio.puertos.MetodoDeDesembolso;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Duration;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * F3.L2.M01 · {@code entregas} fondea sola cuando {@code aportes} avisa que el recaudo del periodo esta listo
 * ({@code aportes.periodo_recaudado}). Nadie tiene que pedir la entrega a mano.
 *
 * <p>La saga (regla 98.3, ADR-028) tiene su estado en {@code entregas.estado_saga}, una fila por periodo:
 *
 * <ol>
 *   <li>El aviso se registra con la marca del evento en la MISMA transaccion: un aviso repetido es un no-op.
 *   <li>Se busca el turno del periodo en la copia de {@code grupos}. Si todavia no llego, la saga espera: la toma el
 *       barrido cuando llegue (fuera de orden).
 *   <li>Se fondea con {@link CU22EntregarPozoCompleto}: le pregunta el recaudo a {@code aportes} FUERA de toda
 *       transaccion. Si {@code aportes} no responde, no se escribe nada y el barrido reintenta.
 *   <li>La clave {@code fondeo-auto-<periodoId>} sale del hecho, no del mensaje, y el fondeo es unico por turno: dos
 *       avisos del mismo periodo (gracia vencida y despues completo) completan el MISMO fondeo.
 * </ol>
 *
 * <p>No toca el fondo del grupo (eso espera a L-01): si falta plata, la entrega queda bloqueada con la deuda
 * conservada, como cuando se pide a mano. <b>El metodo de desembolso es DECISION_REQUIRED</b>: lo da el puerto
 * {@link MetodoDeDesembolso}; si todavia no hay metodo, la saga espera y no fondea. Todo esto esta apagado por omision.
 *
 * <p>H3.S2.M1 (supuesto a confirmar con Pablo): con el pozo FONDEADO la saga sigue SOLA con la autorizacion y la orden
 * de desembolso ({@link DesembolsoAutomatico}, actor SISTEMA con las barreras de dinero intactas). Si todavia no hay
 * cuenta apta, la saga espera y el barrido la retoma; si el recaudo dejo de estar completo, no avanza. La acreditacion
 * es del aviso firmado del proveedor, no de esta saga.
 */
@Service
@ConditionalOnProperty(name = "aportaya.entrega-automatica.habilitada", havingValue = "true")
public class EntregaAutomatica {

    private static final Logger BITACORA = LoggerFactory.getLogger(EntregaAutomatica.class);

    /**
     * Lista CERRADA de lo que no cambia por insistir: el periodo es de otro grupo (22-07) y el monto ya esta autorizado
     * con otro fondeo (22-17). Todo lo demas, tambien un codigo nuevo o desconocido, se reintenta.
     */
    private static final Set<CodigoError> DEFINITIVOS = Set.of(CodigoError.de(22, 7), CodigoError.de(22, 17));

    private static final CodigoError SIN_TITULAR = CodigoError.de(22, 26);

    public enum Resultado {
        /** Fondeada, autorizada y con la orden de desembolso enviada (o ya enviada antes). */
        ORDENADA,
        CON_PENDIENTE,
        /** Fondeada, pero la orden espera: cuenta destino no apta, medida vigente, proveedor o validacion pendiente. */
        ESPERA_DESTINO,
        /** Fondeada, pero aportes informa que el recaudo ya no esta completo: no se ordena el pago. */
        SIN_RECAUDO,
        /** El turno ya no tiene dueño (se retiro): no se entrega a nadie y la plata queda en el grupo. */
        RETENIDA_SIN_TITULAR,
        ESPERA_TURNO,
        ESPERA_APORTES,
        ESPERA_METODO,
        /** Fallo por algo que puede pasar: se vuelve a probar, cada vez mas espaciado. */
        REINTENTO,
        RECHAZADO,
        SIN_PENDIENTE,
        DUPLICADO
    }

    /** Lo que trae {@code aportes.periodo_recaudado}: identificadores y motivo, sin importes. */
    public record PeriodoRecaudado(UUID eventoId, UUID correlationId, UUID periodoId, UUID grupoId, String motivo) {}

    private final PasosDeEntregaAutomatica pasos;
    private final CU22EntregarPozoCompleto pozo;
    private final Reloj reloj;
    private final MetodoDeDesembolso metodos;
    private final DesembolsoAutomatico desembolso;

    public EntregaAutomatica(
            PasosDeEntregaAutomatica pasos,
            CU22EntregarPozoCompleto pozo,
            Reloj reloj,
            MetodoDeDesembolso metodos,
            DesembolsoAutomatico desembolso) {
        this.pasos = pasos;
        this.pozo = pozo;
        this.reloj = reloj;
        this.metodos = metodos;
        this.desembolso = desembolso;
    }

    public Resultado recibir(PeriodoRecaudado aviso) {
        if (!pasos.avisar(
                aviso.eventoId(), aviso.correlationId(), aviso.periodoId(), aviso.grupoId(), aviso.motivo())) {
            return Resultado.DUPLICADO;
        }
        return avanzar(aviso.periodoId());
    }

    /** Un paso de la saga del periodo. Lo llaman el consumidor y el barrido; repetirlo no duplica nada. */
    public Resultado avanzar(UUID periodoId) {
        Pendiente p = pasos.pendiente(periodoId).orElse(null);
        if (p == null) {
            return Resultado.SIN_PENDIENTE;
        }
        try {
            return avanzar(periodoId, p);
        } catch (RuntimeException e) {
            // Cuenta como intento: sin esto el barrido la tomaba primera en cada vuelta y tapaba a las demas.
            BITACORA.error("entrega automatica del periodo {}: fallo el paso", periodoId, e);
            return reintentar(p, "ERROR_INESPERADO", Resultado.REINTENTO);
        }
    }

    private Resultado avanzar(UUID periodoId, Pendiente p) {
        String correlacion = p.saga().correlationId();
        if (p.turno().isEmpty()) {
            return reintentar(p, "TURNO_DESCONOCIDO", Resultado.ESPERA_TURNO);
        }
        var turno = p.turno().get();
        if (!turno.grupoId().equals(p.saga().grupoId())) {
            return rechazar(periodoId, correlacion, "TURNO_DE_OTRO_GRUPO");
        }
        var metodo = metodos.para(turno.titularParticipanteId());
        if (metodo.isEmpty()) {
            pasos.postergar(periodoId, correlacion);
            BITACORA.info("entrega automatica del periodo {}: todavia no hay metodo de desembolso", periodoId);
            return Resultado.ESPERA_METODO;
        }
        if (!MetodoDeDesembolso.METODOS.contains(metodo.get())) {
            return reintentar(p, "METODO_FUERA_DEL_CONTRATO", Resultado.REINTENTO);
        }
        try {
            // Un aviso nuevo de aportes es un hecho nuevo: crea el fondeo o completa el que tenia faltante (R4-17).
            var salida = pozo.fondearOCompletar(
                    new CU22EntregarPozoCompleto.Entrada(
                            turno.grupoId(),
                            periodoId,
                            turno.turnoId(),
                            turno.cupoId(),
                            turno.titularParticipanteId(),
                            metodo.get(),
                            reloj.hoy(),
                            "fondeo-auto-" + periodoId),
                    PasosDeEntregaAutomatica.contexto(correlacion));
            boolean completo = "FONDEADO".equals(salida.estadoDelFondeo());
            BITACORA.info(
                    "entrega automatica del periodo {}: entrega {} {}",
                    periodoId,
                    salida.entregaId(),
                    salida.estadoDelFondeo());
            if (!completo) {
                pasos.cerrar(periodoId, "EN_CURSO", 1, correlacion);
                return Resultado.CON_PENDIENTE;
            }
            return desembolsar(salida.entregaId(), p, metodo.get());
        } catch (ErrorDeNegocio e) {
            if (DEFINITIVOS.contains(e.codigo())) {
                return rechazar(periodoId, correlacion, e.codigo().toString());
            }
            if (SIN_TITULAR.equals(e.codigo())) {
                return retener(periodoId, correlacion);
            }
            // 22-06: aportes, grupos o garantia no contestaron (tambien 401, 403 y 429). 22-09: otro pedido lo movio
            // primero.
            boolean sinRespuesta = CodigoError.de(22, 6).equals(e.codigo())
                    || CodigoError.de(22, 9).equals(e.codigo());
            return reintentar(p, e.codigo().toString(), sinRespuesta ? Resultado.ESPERA_APORTES : Resultado.REINTENTO);
        }
    }

    /** Toma las sagas que esperan desde hace mas de {@code espera} y les da un paso a cada una. */
    public int barrer(Duration espera, int limite) {
        var ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        int avanzadas = 0;
        for (UUID periodoId : pasos.iniciadas(ahora.minus(espera), ahora, limite)) {
            try {
                var r = avanzar(periodoId);
                if (r == Resultado.ORDENADA || r == Resultado.CON_PENDIENTE) {
                    avanzadas++;
                }
            } catch (RuntimeException e) {
                // Una saga rota no frena a las demas; el error queda con su identificador, sin datos de personas.
                BITACORA.error("entrega automatica del periodo {}: fallo el paso", periodoId, e);
            }
        }
        return avanzadas;
    }

    /** Cuantos periodos ya recaudados esperan porque su turno no tiene dueño: la plata esta en el grupo. */
    public int retenidas() {
        return pasos.retenidas();
    }

    /** Cuantos periodos siguen fallando despues de varios intentos, y cuantos terminaron en un rechazo definitivo. */
    public int atascadas() {
        return pasos.atascadas();
    }

    public int fallidas() {
        return pasos.fallidas();
    }

    /** Lo que sigue al fondeo completo: autorizar y ordenar el pago por sistema (H3.S2.M1). */
    private Resultado desembolsar(UUID entregaId, Pendiente p, String metodo) {
        UUID periodoId = p.saga().periodoId();
        String correlacion = p.saga().correlationId();
        return switch (desembolso.avanzar(entregaId, periodoId, metodo, correlacion)) {
            case ORDENADA, YA_ORDENADA -> {
                pasos.cerrar(periodoId, "COMPLETADA", 4, correlacion);
                yield Resultado.ORDENADA;
            }
            case SIN_RECAUDO -> {
                // No avanza: un aviso nuevo de aportes (recaudo otra vez completo) reabre la saga.
                pasos.cerrar(periodoId, "EN_CURSO", 3, correlacion);
                yield Resultado.SIN_RECAUDO;
            }
            case ESPERA_APORTES -> reintentar(p, "APORTES_O_GRUPOS_SIN_RESPUESTA", Resultado.ESPERA_APORTES);
            case ESPERA_IDENTIDAD -> reintentar(p, "IDENTIDAD_SIN_RESPUESTA", Resultado.REINTENTO);
            case ESPERA_DESTINO, ESPERA_PROVEEDOR, ESPERA_MEDIDA, ESPERA_VALIDACION -> {
                pasos.postergar(periodoId, correlacion);
                yield Resultado.ESPERA_DESTINO;
            }
            case SIN_TITULAR -> retener(periodoId, correlacion);
            case CERRADA_POR_UNA_PERSONA -> rechazar(periodoId, correlacion, "ENTREGA_CERRADA_POR_UNA_PERSONA");
        };
    }

    /** Sigue abierta. Repetir no paga dos veces: el fondeo es unico por turno y la orden, por su clave. */
    private Resultado reintentar(Pendiente p, String motivo, Resultado resultado) {
        UUID periodoId = p.saga().periodoId();
        int intento = p.saga().intentos() + 1;
        if (pasos.reintentar(p.saga(), motivo, reloj.ahora().atOffset(ZoneOffset.UTC))) {
            BITACORA.error("entrega automatica del periodo {}: ATASCADA, intento {} ({})", periodoId, intento, motivo);
        } else {
            BITACORA.warn(
                    "entrega automatica del periodo {}: se reintenta, intento {} ({})", periodoId, intento, motivo);
        }
        return resultado;
    }

    /** Queda anotada y abierta: si otra persona toma el cupo, el barrido la entrega; si no, la resuelve el fin del ciclo. */
    private Resultado retener(UUID periodoId, String correlacion) {
        pasos.retener(periodoId, correlacion);
        BITACORA.warn("entrega automatica del periodo {}: RETENIDA, el turno ya no tiene dueño", periodoId);
        return Resultado.RETENIDA_SIN_TITULAR;
    }

    private Resultado rechazar(UUID periodoId, String correlacion, String motivo) {
        pasos.fallar(periodoId, motivo, correlacion);
        // Pide una persona: el aviso no cierra con lo que afirman aportes o grupos.
        BITACORA.error("entrega automatica del periodo {}: RECHAZADA ({})", periodoId, motivo);
        return Resultado.RECHAZADO;
    }
}
