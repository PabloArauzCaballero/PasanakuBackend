package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDeclaracion;
import bo.aportaya.garantia.dominio.EsperaDelAviso;
import bo.aportaya.garantia.dominio.EstadoDelExpediente;
import bo.aportaya.garantia.dominio.MotivoDeAnulacion;
import bo.aportaya.garantia.dominio.puertos.ObligacionesEnMora.Lectura;
import bo.aportaya.garantia.infraestructura.AvisosDeMoraRepositorio;
import bo.aportaya.garantia.infraestructura.AvisosDeMoraRepositorio.AvisoDeMora;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.garantia.infraestructura.ReemplazoDeExpedientes;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * R19-02 · P-16 «la cuota impaga pasa a EN_MORA y sigue el debido proceso»: cada paso con el que un aviso de mora termina en
 * un expediente de CU-25, por el camino EXISTENTE ({@link CU25DeclararIncumplimiento}). Una transaccion por paso y ninguna
 * llamada remota adentro: las preguntas las hace {@link ExpedientePorCuotaEnMora}.
 *
 * <p><b>Un aviso se guarda y despues se resuelve</b> (R-GAR-24): aportes avisa cada cuota una sola vez, asi que lo que no se
 * pueda resolver ahora queda en {@code garantia.aviso_de_mora} y se retoma. Cada paso exige el estado del que parte, con el
 * candado de la fila: dos copias a la vez no abren dos expedientes ni avisan dos veces.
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

    /** Lo que tarda como mucho un intento: pasado eso, si la copia que lo tomo se cayo, lo toma otra. */
    private static final Duration PRESTAMO = Duration.ofMinutes(10);

    public enum Resultado {
        ABIERTO,
        YA_EXISTIA,
        DUPLICADO,
        /** La cuota ya no se debia: no hay de que acusar a nadie. */
        YA_NO_SE_DEBE,
        /** El pago entro mientras se abria: el expediente quedo anulado, sin efecto. */
        ANULADO,
        /** Todavia no se sabe, o todavia no toca: se retoma solo. */
        EN_ESPERA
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
            OffsetDateTime avisadaEn) {}

    private final Datos datos;
    private final CU25DeclararIncumplimiento cu25;
    private final ExpedienteRepositorio expedientes;
    private final AvisosDeMoraRepositorio avisos;
    private final ReemplazoDeExpedientes reemplazos = new ReemplazoDeExpedientes();
    private final Reloj reloj;
    private final Consumidos consumidos = new Consumidos("garantia");

    public AperturaAutomaticaDelExpediente(
            Datos datos,
            CU25DeclararIncumplimiento cu25,
            ExpedienteRepositorio expedientes,
            AvisosDeMoraRepositorio avisos,
            Reloj reloj) {
        this.datos = datos;
        this.cu25 = cu25;
        this.expedientes = expedientes;
        this.avisos = avisos;
        this.reloj = reloj;
    }

    /** El mensaje es nuevo o ya se habia leido, y como esta el aviso de su cuota: vacio si es de antes de la cola. */
    public record Recibido(boolean nuevo, Optional<AvisoDeMora> aviso) {}

    /** Guarda el aviso y marca el mensaje, juntos o ninguno. */
    @Transactional
    public Recibido recibir(CuotaEnMora e) {
        return datos.conContexto(contexto(e.correlationId()), dsl -> {
            boolean nuevo = consumidos.registrar(dsl, e.eventoId(), CONSUMIDOR);
            if (nuevo) {
                avisos.recibir(
                        dsl,
                        new AvisoDeMora(
                                UUID.randomUUID(),
                                e.obligacionId(),
                                e.correlationId(),
                                e.grupoId(),
                                e.periodoId(),
                                e.cupoId(),
                                e.participanteId(),
                                null,
                                AvisosDeMoraRepositorio.PENDIENTE,
                                0),
                        e.eventoId(),
                        ahora());
            }
            return new Recibido(nuevo, avisos.deLaCuota(dsl, e.obligacionId()));
        });
    }

    @Transactional
    public List<AvisoDeMora> tomar(int tanda) {
        return datos.conContexto(
                contexto(UUID.randomUUID()), dsl -> avisos.tomar(dsl, ahora(), ahora().plus(PRESTAMO), tanda));
    }

    /** El codigo del expediente automatico: determinista por obligacion y por cuantos hubo antes (20 caracteres, {@code uq_..._codigo}). */
    static String codigoDe(UUID obligacionId, int cuantosHubo) {
        String cuota = obligacionId.toString().replace("-", "").toUpperCase();
        String vez = cuantosHubo == 0 ? "" : "-R" + cuantosHubo;
        return "MORA-" + cuota.substring(0, 15 - vez.length()) + vez;
    }

    @Transactional
    public Resultado abrir(AvisoDeMora a, Lectura deuda, UUID usuarioId) {
        ContextoSesion ctx = contexto(a.correlationId());
        if (datos.conContexto(ctx, dsl -> avisos.bloquear(dsl, a.id(), AvisosDeMoraRepositorio.PENDIENTE))
                .isEmpty()) {
            return Resultado.DUPLICADO;
        }
        LocalDate hoy = reloj.hoy();
        int dias = (int) ChronoUnit.DAYS.between(deuda.finDeGracia(), hoy);
        int cuantosHubo = datos.conContexto(ctx, dsl -> reemplazos.cuantosDe(dsl, a.obligacionId()));
        var salida = cu25.abrir(
                new EntradaDeclaracion(
                        codigoDe(a.obligacionId(), cuantosHubo),
                        usuarioId,
                        a.participanteId(),
                        a.grupoId(),
                        a.periodoId(),
                        a.cupoId(),
                        a.obligacionId(),
                        "APORTE_IMPAGO",
                        "LEVE",
                        "AUTOMATICO_VENCIMIENTO",
                        deuda.saldoPendiente(),
                        dias,
                        false,
                        "LOG_SISTEMA",
                        // Lo lee la persona en la app: sin siglas ni nombres de servicios.
                        "La cuota figura sin pagar. "
                                + (dias == 1 ? "Pasó 1 día" : "Pasaron " + dias + " días")
                                + " desde que terminó el plazo de gracia",
                        null,
                        null),
                ctx);
        String estado =
                salida.esNuevo() ? AvisosDeMoraRepositorio.POR_CONFIRMAR : AvisosDeMoraRepositorio.YA_TENIA_EXPEDIENTE;
        pasarA(ctx, a, estado, salida.expedienteId());
        return salida.esNuevo() ? Resultado.ABIERTO : Resultado.YA_EXISTIA;
    }

    /** Despues de abrir se confirmo que la cuota se sigue debiendo: recien ahora se le avisa a la persona. */
    @Transactional
    public Resultado confirmar(UUID avisoId, UUID correlationId) {
        ContextoSesion ctx = contexto(correlationId);
        var a = porConfirmar(ctx, avisoId);
        if (a.isEmpty()) {
            return Resultado.DUPLICADO;
        }
        UUID expediente = a.get().registroId();
        boolean terminado = datos.conContexto(
                ctx, dsl -> EstadoDelExpediente.esTerminal(expedientes.estadoCorriente(dsl, expediente)));
        pasarA(
                ctx,
                a.get(),
                terminado ? AvisosDeMoraRepositorio.YA_TENIA_EXPEDIENTE : AvisosDeMoraRepositorio.AVISADO,
                expediente);
        if (!terminado) {
            cu25.avisar(expediente, ctx);
        }
        return terminado ? Resultado.DUPLICADO : Resultado.ABIERTO;
    }

    /**
     * La cuota dejo de deberse, o se le corrio la fecha, mientras se abria. Se cierra como error nuestro: no cuenta como atraso
     * ni como reincidencia, y a la persona no se le aviso. Si se reprogramo, el aviso vuelve a la cola: al terminar la gracia
     * nueva, si se sigue debiendo, se abre el que lo reemplaza (R-GAR-23).
     */
    @Transactional
    public Resultado anular(UUID avisoId, UUID correlationId, MotivoDeAnulacion motivo) {
        ContextoSesion ctx = contexto(correlationId);
        var a = porConfirmar(ctx, avisoId);
        if (a.isEmpty()) {
            return Resultado.DUPLICADO;
        }
        boolean anulado = datos.conContexto(ctx, dsl -> {
            var expediente = expedientes.bloquear(dsl, a.get().registroId()).orElseThrow();
            String actual = expedientes.estadoCorriente(dsl, expediente.id());
            if (EstadoDelExpediente.esTerminal(actual)) {
                return false;
            }
            reemplazos.anular(dsl, expediente, actual, motivo, ahora());
            return true;
        });
        boolean vuelve = anulado && motivo == MotivoDeAnulacion.REPROGRAMADA;
        pasarA(ctx, a.get(), vuelve ? AvisosDeMoraRepositorio.PENDIENTE : AvisosDeMoraRepositorio.YA_NO_SE_DEBE, null);
        return anulado ? Resultado.ANULADO : Resultado.DUPLICADO;
    }

    /** La cuota no se debe y no se habia abierto nada. */
    @Transactional
    public Resultado cerrar(AvisoDeMora a) {
        ContextoSesion ctx = contexto(a.correlationId());
        if (datos.conContexto(ctx, dsl -> avisos.bloquear(dsl, a.id(), AvisosDeMoraRepositorio.PENDIENTE))
                .isEmpty()) {
            return Resultado.DUPLICADO;
        }
        pasarA(ctx, a, AvisosDeMoraRepositorio.YA_NO_SE_DEBE, null);
        return Resultado.YA_NO_SE_DEBE;
    }

    /** Se retoma en {@code hasta}, o segun cuantas veces se intento. */
    @Transactional
    public Resultado esperar(UUID obligacionId, UUID correlationId, EsperaDelAviso espera, LocalDate hasta) {
        return datos.conContexto(contexto(correlationId), dsl -> {
            avisos.deLaCuota(dsl, obligacionId)
                    .filter(AvisoDeMora::abierto)
                    .ifPresent(a -> avisos.esperar(
                            dsl,
                            a,
                            espera,
                            hasta != null
                                    ? hasta.atStartOfDay(Reloj.ZONA).toOffsetDateTime()
                                    : ahora().plus(espera.demora(a.intentos())),
                            ahora()));
            return Resultado.EN_ESPERA;
        });
    }

    private Optional<AvisoDeMora> porConfirmar(ContextoSesion ctx, UUID avisoId) {
        return datos.conContexto(ctx, dsl -> avisos.bloquear(dsl, avisoId, AvisosDeMoraRepositorio.POR_CONFIRMAR));
    }

    private void pasarA(ContextoSesion ctx, AvisoDeMora a, String estado, UUID registroId) {
        datos.conContexto(ctx, dsl -> {
            avisos.pasarA(dsl, a.id(), estado, registroId, ahora());
            return null;
        });
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }

    private static ContextoSesion contexto(UUID correlationId) {
        return ContextoSesion.deSistema(PROCESO, new Traza(correlationId.toString()));
    }
}
