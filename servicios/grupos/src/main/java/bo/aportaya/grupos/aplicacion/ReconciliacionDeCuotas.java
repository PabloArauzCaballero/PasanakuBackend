package bo.aportaya.grupos.aplicacion;

import bo.aportaya.grupos.dominio.puertos.CuotasDelPeriodo;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * R8-18 · la red de seguridad de las cuotas, contra la FUENTE DE VERDAD y no contra lo que retiene el broker: cada periodo
 * que `grupos` tiene ABIERTO (en un grupo en curso) se le pregunta a `aportes`, por su API, si ya tiene cuotas
 * ({@link CuotasDelPeriodo}). Al que no tiene se le vuelve a publicar {@code grupos.periodo_abierto}
 * ({@link PeriodosPorReconciliar#reavisar}), y el consumidor idempotente de `aportes` genera las cuotas una sola vez.
 *
 * <p>Recorre por lotes en orden de id (keyset): nunca carga todo; cada lote empieza despues del ultimo id visto, asi que la
 * vuelta termina. Plazo de la vuelta: si se pasa, corta con excepcion (la vuelta queda en ERROR). Sin transaccion propia:
 * la pregunta HTTP va fuera de toda transaccion (invariante 6); leer el lote y re-avisar son transacciones cortas.
 *
 * <p>R8-19: «aportes no contesto» no es «no tiene cuotas» ni «tiene»: se cuenta aparte ({@code sinRespuesta}) y el trabajo
 * marca la vuelta en ERROR.
 */
@Service
public class ReconciliacionDeCuotas {

    private static final Logger LOG = LoggerFactory.getLogger(ReconciliacionDeCuotas.class);

    private final PeriodosPorReconciliar periodos;
    private final CuotasDelPeriodo cuotas;
    private final int tamanoDeLote;
    private final Duration margen;
    private final Duration plazo;

    /** Lo que dejo una vuelta. {@code sinCuotas} es la senal de alerta: periodos ABIERTO que aportes dice no tener cubiertos. */
    public record Vuelta(int revisados, int sinCuotas, int reavisados, int sinRespuesta) {}

    public ReconciliacionDeCuotas(
            PeriodosPorReconciliar periodos,
            CuotasDelPeriodo cuotas,
            @Value("${aportaya.grupos.trabajos.reconciliacion-cuotas.lote:100}") int tamanoDeLote,
            @Value("${aportaya.grupos.trabajos.reconciliacion-cuotas.margen:PT15M}") Duration margen,
            @Value("${aportaya.grupos.trabajos.reconciliacion-cuotas.plazo:PT5M}") Duration plazo) {
        this.periodos = periodos;
        this.cuotas = cuotas;
        this.tamanoDeLote = tamanoDeLote;
        this.margen = margen;
        this.plazo = plazo;
    }

    public Vuelta reconciliar(Traza traza) {
        long vence = System.nanoTime() + plazo.toNanos();
        UUID desde = new UUID(0L, 0L);
        int revisados = 0;
        int sinCuotas = 0;
        int reavisados = 0;
        int sinRespuesta = 0;
        while (true) {
            if (System.nanoTime() > vence) {
                throw new IllegalStateException("La reconciliacion de cuotas no termino en " + plazo + ".");
            }
            List<UUID> lote = periodos.lote(desde, tamanoDeLote, margen.toSeconds(), traza);
            if (lote.isEmpty()) {
                break;
            }
            for (UUID periodo : lote) {
                revisados++;
                var estado = cuotas.delPeriodo(periodo);
                if (estado.isEmpty()) {
                    sinRespuesta++;
                } else if (estado.get() == CuotasDelPeriodo.Estado.SIN_CUOTAS) {
                    sinCuotas++;
                    boolean reavisado = periodos.reavisar(periodo, traza);
                    if (reavisado) reavisados++;
                    // Solo ids: nunca montos ni personas (regla 90.2.1).
                    LOG.warn(
                            "R8-18 · periodo {} ABIERTO sin cuotas en aportes: re-aviso {}",
                            periodo,
                            reavisado ? "publicado" : "omitido (ya no esta ABIERTO)");
                }
            }
            desde = lote.getLast();
        }
        return new Vuelta(revisados, sinCuotas, reavisados, sinRespuesta);
    }
}
