package bo.aportaya.aportes.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-21 · «Al abrir el periodo se generan las obligaciones» (flujo 1), disparado por {@code grupos.periodo_abierto} (B-15,
 * R8-01 de REV-8, F2.L1.M04): las cuotas 2..N nacen solas, sin el endpoint de operaciones.
 *
 * <p>El evento trae el calendario que {@code grupos} afirma —el mismo que su {@code GET …/calendario-de-aportes}—, asi que
 * no se pregunta nada (un consumidor no tiene el token de nadie) y se generan las obligaciones con las MISMAS reglas y el
 * MISMO registro que el endpoint ({@link GenerarObligacionesDelPeriodo#generarDesde}).
 *
 * <p>Idempotente dos veces: por {@code event_id} (la marca de {@link Consumidos} va en la MISMA transaccion que las
 * obligaciones) y, si el periodo llegara re-emitido con otro id o su cuota ya la hubiera abierto {@code grupo_iniciado},
 * por la unicidad periodo + cupo, que deja cero nuevas y no emite nada. Un calendario que no cierra (no ABIERTO, sin
 * cupos, importe no positivo, monedas mezcladas, gracia antes del vencimiento) se RECHAZA con la excepcion de la validacion
 * y la transaccion se revierte entera: la marca tampoco queda.
 *
 * <p>P-16: en la misma transaccion, {@link MoraDeCuotasVencidas} pasa a {@code EN_MORA} las cuotas vencidas e impagas
 * de periodos anteriores del grupo. La apertura no se frena por ellas.
 */
@Service
public class CU21AbrirCuotaDelPeriodo {

    /** Quien consume, para la marca de eventos ya procesados. */
    public static final String CONSUMIDOR = "aportes.periodo-abierto";

    /** El proceso que atiende el evento: fijo y propio, no es una persona ni una fila de usuario. */
    private static final java.util.UUID PROCESO = java.util.UUID.fromString("00000000-0000-0000-0000-00000000a5e4");

    public enum Resultado {
        GENERADA,
        DUPLICADO
    }

    /** Lo que {@code grupos.periodo_abierto} trae, ya con tipos: el borde con Kafka lee y convierte. */
    public record PeriodoAbierto(
            java.util.UUID eventoId, java.util.UUID correlationId, CalendarioDelPeriodo.Periodo periodo) {}

    /** {@code enMora}: cuotas de periodos anteriores que esta apertura paso a {@code EN_MORA} (P-16). */
    public record Salida(Resultado resultado, int creadas, int enMora) {}

    private final Datos datos;
    private final Consumidos consumidos;
    private final GenerarObligacionesDelPeriodo generar;
    private final MoraDeCuotasVencidas mora;
    private final AnularCuotasDelRetirado retirados;

    public CU21AbrirCuotaDelPeriodo(
            Datos datos,
            Consumidos consumidos,
            GenerarObligacionesDelPeriodo generar,
            MoraDeCuotasVencidas mora,
            AnularCuotasDelRetirado retirados) {
        this.datos = datos;
        this.consumidos = consumidos;
        this.generar = generar;
        this.mora = mora;
        this.retirados = retirados;
    }

    @Transactional
    public Salida procesar(PeriodoAbierto e) {
        ContextoSesion ctx =
                ContextoSesion.deSistema(PROCESO, new Traza(e.correlationId().toString()));
        boolean nuevo = datos.conContexto(ctx, dsl -> consumidos.registrar(dsl, e.eventoId(), CONSUMIDOR));
        if (!nuevo) {
            return new Salida(Resultado.DUPLICADO, 0, 0);
        }
        // Misma transaccion que la marca: o quedan la marca y las obligaciones, o ninguna.
        var salida = generar.generarDesde(e.periodo(), ctx);
        // Quien se retiro antes de que esta apertura se procesara no debe esta cuota.
        datos.conContexto(
                ctx,
                dsl -> retirados.alAbrir(
                        dsl,
                        e.periodo().periodoId(),
                        e.periodo().cupos().stream()
                                .map(c -> c.participanteId())
                                .toList(),
                        e.correlationId()));
        // P-16: la apertura de N procede aunque haya cuotas anteriores impagas; las vencidas pasan a EN_MORA en esta
        // MISMA transaccion (si algo falla, no queda ni la marca, ni las cuotas de N, ni el cambio de estado).
        int enMora = datos.conContexto(ctx, dsl -> mora.alAbrir(dsl, e.periodo(), e.correlationId()))
                .size();
        return new Salida(Resultado.GENERADA, salida.creadas(), enMora);
    }
}
