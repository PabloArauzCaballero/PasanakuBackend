package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDeclaracion;
import bo.aportaya.garantia.dominio.EstadoDelExpediente;
import bo.aportaya.garantia.dominio.MotivoDeAnulacion;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.garantia.infraestructura.ReemplazoDeExpedientes;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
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
 * expediente se anula. La marca es durable: si aportes no contesta, el reintento retoma desde ahi.
 *
 * <p><b>No sanciona</b> (regla 91.4): el expediente nace {@code NOTIFICADO} con su plazo de descargo guardado y la
 * evidencia automatica; restringir, cubrir con el fondo, reemplazar o bajar reputacion siguen exigiendo los pasos
 * posteriores de CU-25 (descargo, resolucion) y sus propios casos de uso.
 */
@Service
public class AperturaAutomaticaDelExpediente {

    public static final String CONSUMIDOR = "garantia.cuotas-en-mora";

    /** El expediente se abrio y falta volver a preguntar si la cuota se sigue debiendo. */
    static final String POR_REVISAR = CONSUMIDOR + ".por-revisar";

    static final String REVISADO = CONSUMIDOR + ".revisado";

    /** El identificador de proceso del actor Sistema; no es una persona ni una fila de usuario. */
    static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-0000000000f1");

    public enum Resultado {
        ABIERTO,
        YA_EXISTIA,
        DUPLICADO,
        /** El aviso llego cuando la cuota ya no se debia: no hay de que acusar a nadie. */
        YA_NO_SE_DEBE,
        /** El pago entro mientras se abria: el expediente quedo anulado, sin efecto. */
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
            int diasMora,
            OffsetDateTime avisadaEn) {

        /** Lo que se debe hoy y los dias de mora de hoy: los que decia el aviso mas los que pasaron desde entonces. */
        CuotaEnMora alDia(Dinero loQueSeDebeHoy, LocalDate hoy) {
            long pasaron = ChronoUnit.DAYS.between(
                    avisadaEn.atZoneSameInstant(Reloj.ZONA).toLocalDate(), hoy);
            return new CuotaEnMora(
                    eventoId,
                    correlationId,
                    obligacionId,
                    grupoId,
                    periodoId,
                    cupoId,
                    participanteId,
                    loQueSeDebeHoy,
                    diasMora + (int) Math.max(0, pasaron),
                    avisadaEn);
        }
    }

    private final Datos datos;
    private final CU25DeclararIncumplimiento cu25;
    private final ExpedienteRepositorio expedientes;
    private final ReemplazoDeExpedientes reemplazos = new ReemplazoDeExpedientes();
    private final Reloj reloj;
    private final Consumidos consumidos = new Consumidos("garantia");

    public AperturaAutomaticaDelExpediente(
            Datos datos, CU25DeclararIncumplimiento cu25, ExpedienteRepositorio expedientes, Reloj reloj) {
        this.datos = datos;
        this.cu25 = cu25;
        this.expedientes = expedientes;
        this.reloj = reloj;
    }

    /** Hasta donde llego este aviso. Los consumidos antes de que existiera la revision cuentan como terminados. */
    @Transactional(readOnly = true)
    public Avance avanceDe(CuotaEnMora e) {
        return datos.conContexto(contexto(e), dsl -> {
            var marcas = dsl.fetch(
                            "SELECT consumidor FROM garantia.evento_consumido WHERE id_evento = ? AND consumidor IN (?, ?, ?)",
                            e.eventoId(),
                            CONSUMIDOR,
                            POR_REVISAR,
                            REVISADO)
                    .getValues("consumidor", String.class);
            if (marcas.isEmpty()) {
                return Avance.NUEVO;
            }
            return marcas.contains(POR_REVISAR) && !marcas.contains(REVISADO) ? Avance.POR_REVISAR : Avance.TERMINADO;
        });
    }

    /** El codigo del expediente automatico: determinista por obligacion y por cuantos hubo antes (20 caracteres, {@code uq_..._codigo}). */
    static String codigoDe(UUID obligacionId, int cuantosHubo) {
        String cuota = obligacionId.toString().replace("-", "").toUpperCase();
        return cuantosHubo == 0
                ? "MORA-" + cuota.substring(0, 15)
                : "MORA-" + cuota.substring(0, 12) + "-R" + cuantosHubo;
    }

    @Transactional
    public Resultado abrir(CuotaEnMora e, UUID usuarioId) {
        ContextoSesion ctx = contexto(e);
        boolean nuevo = datos.conContexto(ctx, dsl -> consumidos.registrar(dsl, e.eventoId(), CONSUMIDOR));
        if (!nuevo) {
            return Resultado.DUPLICADO;
        }
        int cuantosHubo = datos.conContexto(ctx, dsl -> reemplazos.cuantosDe(dsl, e.obligacionId()));
        var salida = cu25.abrir(
                new EntradaDeclaracion(
                        codigoDe(e.obligacionId(), cuantosHubo),
                        usuarioId,
                        e.participanteId(),
                        e.grupoId(),
                        e.periodoId(),
                        e.cupoId(),
                        e.obligacionId(),
                        "APORTE_IMPAGO",
                        "LEVE",
                        "AUTOMATICO_VENCIMIENTO",
                        e.montoPendiente(),
                        e.diasMora(),
                        false,
                        "LOG_SISTEMA",
                        // Lo lee la persona en la app: sin siglas ni nombres de servicios.
                        "La cuota figura sin pagar. "
                                + (e.diasMora() == 1 ? "Pasó 1 día" : "Pasaron " + e.diasMora() + " días")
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

    /** Despues de abrir se confirmo que la cuota se sigue debiendo: recien ahora se le avisa a la persona. */
    @Transactional
    public Resultado confirmar(CuotaEnMora e) {
        ContextoSesion ctx = contexto(e);
        return datos.conContexto(ctx, dsl -> {
            if (!consumidos.registrar(dsl, e.eventoId(), REVISADO)) {
                return Resultado.DUPLICADO;
            }
            cu25.avisar(
                    expedientes
                            .porObligacion(dsl, e.obligacionId())
                            .orElseThrow()
                            .id(),
                    ctx);
            return Resultado.ABIERTO;
        });
    }

    /** La cuota dejo de deberse (o de estar vencida) mientras se abria. Se cierra como error nuestro: no cuenta como atraso ni como reincidencia, y a la persona no se le aviso. */
    @Transactional
    public Resultado anular(CuotaEnMora e, MotivoDeAnulacion motivo) {
        return datos.conContexto(contexto(e), dsl -> {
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
            reemplazos.anular(dsl, expediente, actual, motivo, reloj.ahora().atOffset(ZoneOffset.UTC));
            return Resultado.ANULADO;
        });
    }

    private static ContextoSesion contexto(CuotaEnMora e) {
        return ContextoSesion.deSistema(PROCESO, new Traza(e.correlationId().toString()));
    }
}
