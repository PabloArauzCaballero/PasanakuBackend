package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDeclaracion;
import bo.aportaya.garantia.dominio.EstadoDelExpediente;
import bo.aportaya.garantia.dominio.puertos.ObligacionesEnMora.Lectura;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * R19-02 · P-16 «la cuota impaga pasa a EN_MORA y sigue el debido proceso»: con el titular ya resuelto, abre el expediente
 * de CU-25 por el camino EXISTENTE ({@link CU25DeclararIncumplimiento#declarar}), como lo define CU-25 «Actores y
 * disparador»: el sistema detecta, vencida la gracia de una {@code obligacion_aporte}.
 *
 * <p>Una transaccion: la marca del evento ({@code evento_consumido}) y el expediente quedan juntos o no queda ninguno. Un
 * expediente por obligacion ({@code porObligacion} dentro de {@code declarar}): el mismo hecho republicado con otro
 * {@code event_id}, o un expediente que el organizador ya declaro a mano, no abre otro.
 *
 * <p><b>Se revisa una vez</b>: al abrir queda la marca {@link #POR_REVISAR}. Si despues de abrir la cuota ya no se debe, el
 * expediente se anula. La marca es durable: si el dueno no contesta, el reintento retoma desde ahi.
 *
 * <p><b>No sanciona</b> (regla 91.4): el expediente nace {@code NOTIFICADO} con su plazo de descargo guardado y la
 * evidencia automatica; restringir, cubrir con el fondo, reemplazar o bajar reputacion siguen exigiendo los pasos
 * posteriores de CU-25 (descargo, resolucion) y sus propios casos de uso.
 */
@Service
public class AperturaAutomaticaDelExpediente {

    public static final String CONSUMIDOR = "garantia.cuotas-en-mora";

    /** El identificador de proceso del actor Sistema; no es una persona ni una fila de usuario. */
    static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-0000000000f1");

    /** El expediente se abrio y falta volver a preguntar si la cuota se sigue debiendo. */
    static final String POR_REVISAR = CONSUMIDOR + ".por-revisar";

    static final String REVISADO = CONSUMIDOR + ".revisado";

    public enum Resultado {
        ABIERTO,
        YA_EXISTIA,
        DUPLICADO,
        /** La cuota ya no se debia: no se abrio nada. */
        SIN_DEUDA,
        /** Se pago mientras se abria: el expediente quedo anulado, sin efecto. */
        ANULADO
    }

    enum Avance {
        NUEVO,
        POR_REVISAR,
        TERMINADO
    }

    /** Lo que {@code aportes.cuota_en_mora} trae, ya con tipos: el borde con Kafka valida y convierte. */
    public record CuotaEnMora(
            UUID eventoId,
            UUID correlationId,
            UUID obligacionId,
            UUID grupoId,
            UUID periodoId,
            UUID cupoId,
            UUID participanteId,
            Dinero montoPendiente,
            int diasMora) {}

    private final Datos datos;
    private final CU25DeclararIncumplimiento cu25;
    private final ExpedienteRepositorio expedientes;
    private final Outbox outbox;
    private final Reloj reloj;
    private final Consumidos consumidos = new Consumidos("garantia");

    public AperturaAutomaticaDelExpediente(
            Datos datos,
            CU25DeclararIncumplimiento cu25,
            ExpedienteRepositorio expedientes,
            Outbox outbox,
            Reloj reloj) {
        this.datos = datos;
        this.cu25 = cu25;
        this.expedientes = expedientes;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    /** El codigo del expediente automatico: determinista por obligacion (20 caracteres, {@code uq_..._codigo}). */
    static String codigoDe(UUID obligacionId) {
        return "MORA-"
                + obligacionId.toString().replace("-", "").substring(0, 15).toUpperCase();
    }

    /** Hasta donde llego este aviso. Los que se consumieron antes de que existiera la revision cuentan como terminados. */
    @Transactional(readOnly = true)
    public Avance avanceDe(UUID eventoId) {
        return datos.conContexto(contexto(eventoId), dsl -> {
            var marcas = dsl.fetch(
                            "SELECT consumidor FROM garantia.evento_consumido WHERE id_evento = ? AND consumidor LIKE ?",
                            eventoId,
                            CONSUMIDOR + "%")
                    .getValues("consumidor", String.class);
            if (marcas.isEmpty()) {
                return Avance.NUEVO;
            }
            return marcas.contains(POR_REVISAR) && !marcas.contains(REVISADO) ? Avance.POR_REVISAR : Avance.TERMINADO;
        });
    }

    /** Abre con las cifras de HOY que da el dueno de la cuota, no con las del aviso. */
    @Transactional
    public Resultado abrir(CuotaEnMora e, Lectura deuda, UUID usuarioId) {
        ContextoSesion ctx = contexto(e.correlationId());
        if (!datos.conContexto(ctx, dsl -> consumidos.registrar(dsl, e.eventoId(), CONSUMIDOR))) {
            return Resultado.DUPLICADO;
        }
        var salida = cu25.declarar(
                new EntradaDeclaracion(
                        codigoDe(e.obligacionId()),
                        usuarioId,
                        e.participanteId(),
                        e.grupoId(),
                        e.periodoId(),
                        e.cupoId(),
                        e.obligacionId(),
                        "APORTE_IMPAGO",
                        "LEVE",
                        "AUTOMATICO_VENCIMIENTO",
                        deuda.saldoPendiente(),
                        deuda.diasMora(),
                        false,
                        "LOG_SISTEMA",
                        // Lo lee la persona en la app: sin siglas ni nombres de servicios.
                        "La cuota figura sin pagar. "
                                + (deuda.diasMora() == 1 ? "Pasó 1 día" : "Pasaron " + deuda.diasMora() + " días")
                                + " desde que terminó el plazo de gracia",
                        null,
                        null),
                ctx);
        if (!salida.esNuevo()) {
            return Resultado.YA_EXISTIA;
        }
        datos.conContexto(ctx, dsl -> consumidos.registrar(dsl, e.eventoId(), POR_REVISAR));
        return Resultado.ABIERTO;
    }

    /** La cuota ya no se debia antes de abrir: no hay expediente, y queda dicho por que. */
    @Transactional
    public Resultado sinDeuda(CuotaEnMora e) {
        return datos.conContexto(contexto(e.correlationId()), dsl -> {
            if (!consumidos.registrar(dsl, e.eventoId(), CONSUMIDOR)) {
                return Resultado.DUPLICADO;
            }
            avisar(dsl, e, "garantia.expediente_no_abierto", "obligacion_aporte", e.obligacionId());
            return Resultado.SIN_DEUDA;
        });
    }

    /** Despues de abrir se confirmo que la cuota se sigue debiendo: el expediente sigue su curso. */
    @Transactional
    public Resultado confirmar(CuotaEnMora e) {
        return datos.conContexto(contexto(e.correlationId()), dsl -> {
            consumidos.registrar(dsl, e.eventoId(), REVISADO);
            return Resultado.ABIERTO;
        });
    }

    /** El pago entro mientras se abria. Se cierra como error nuestro: no cuenta como atraso ni como reincidencia. */
    @Transactional
    public Resultado anular(CuotaEnMora e) {
        return datos.conContexto(contexto(e.correlationId()), dsl -> {
            if (!consumidos.registrar(dsl, e.eventoId(), REVISADO)) {
                return Resultado.DUPLICADO;
            }
            var expediente = expedientes
                    .porObligacion(dsl, e.obligacionId())
                    .flatMap(x -> expedientes.bloquear(dsl, x.id()))
                    .orElseThrow();
            String actual = expedientes.estadoCorriente(dsl, expediente.id());
            if (EstadoDelExpediente.esTerminal(actual)) {
                return Resultado.DUPLICADO;
            }
            expedientes.registrarTransicion(
                    dsl,
                    expediente.id(),
                    actual,
                    EstadoDelExpediente.ANULADO_POR_ERROR,
                    "Improcedente: la cuota se pago mientras se abria el expediente",
                    expediente.montoInvolucrado(),
                    null,
                    true,
                    reloj.ahora().atOffset(ZoneOffset.UTC));
            avisar(dsl, e, "garantia.incumplimiento_anulado", "registro_incumplimiento", expediente.id());
            return Resultado.ANULADO;
        });
    }

    private void avisar(DSLContext dsl, CuotaEnMora e, String tipo, String agregado, UUID agregadoId) {
        outbox.emitir(
                dsl,
                new EventoDominio(
                        tipo,
                        agregado,
                        agregadoId,
                        Map.of(
                                "obligacionId", e.obligacionId().toString(),
                                "avisoId", e.eventoId().toString(),
                                "motivo", "CUOTA_SIN_DEUDA"),
                        e.correlationId()));
    }

    private static ContextoSesion contexto(UUID correlacion) {
        return ContextoSesion.deSistema(PROCESO, new Traza(correlacion.toString()));
    }
}
