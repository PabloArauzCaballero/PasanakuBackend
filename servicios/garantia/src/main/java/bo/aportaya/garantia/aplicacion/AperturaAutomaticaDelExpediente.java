package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDeclaracion;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import java.time.LocalDate;
import java.time.OffsetDateTime;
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
 * <p><b>No sanciona</b> (regla 91.4): el expediente nace {@code NOTIFICADO} con su plazo de descargo guardado y la
 * evidencia automatica; restringir, cubrir con el fondo, reemplazar o bajar reputacion siguen exigiendo los pasos
 * posteriores de CU-25 (descargo, resolucion) y sus propios casos de uso.
 */
@Service
public class AperturaAutomaticaDelExpediente {

    public static final String CONSUMIDOR = "garantia.cuotas-en-mora";

    /** El identificador de proceso del actor Sistema; no es una persona ni una fila de usuario. */
    static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-0000000000f1");

    public enum Resultado {
        ABIERTO,
        YA_EXISTIA,
        DUPLICADO,
        /** El aviso llego cuando la cuota ya no se debia: no hay de que acusar a nadie. */
        YA_NO_SE_DEBE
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
    private final Consumidos consumidos = new Consumidos("garantia");

    public AperturaAutomaticaDelExpediente(Datos datos, CU25DeclararIncumplimiento cu25) {
        this.datos = datos;
        this.cu25 = cu25;
    }

    /** El codigo del expediente automatico: determinista por obligacion (20 caracteres, {@code uq_..._codigo}). */
    static String codigoDe(UUID obligacionId) {
        return "MORA-"
                + obligacionId.toString().replace("-", "").substring(0, 15).toUpperCase();
    }

    @Transactional
    public Resultado abrir(CuotaEnMora e, UUID usuarioId) {
        ContextoSesion ctx =
                ContextoSesion.deSistema(PROCESO, new Traza(e.correlationId().toString()));
        boolean nuevo = datos.conContexto(ctx, dsl -> consumidos.registrar(dsl, e.eventoId(), CONSUMIDOR));
        if (!nuevo) {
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
        return salida.esNuevo() ? Resultado.ABIERTO : Resultado.YA_EXISTIA;
    }
}
