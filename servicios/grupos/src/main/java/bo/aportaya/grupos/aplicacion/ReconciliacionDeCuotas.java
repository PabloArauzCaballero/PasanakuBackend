package bo.aportaya.grupos.aplicacion;

import bo.aportaya.grupos.dominio.puertos.CuotasDelPeriodo;
import bo.aportaya.grupos.infraestructura.CalendarioDelGrupoRepositorio.PorReconciliar;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * R8-18 · la red de seguridad de las cuotas, contra la FUENTE DE VERDAD y no contra lo que retiene el broker: por cada
 * periodo que `grupos` tiene ABIERTO (en un grupo en curso) y todavia no confirmo, se le pregunta a `aportes`, por su API,
 * cuantas cuotas tiene ({@link CuotasDelPeriodo}).
 *
 * <ul>
 *   <li>R8-20: el conteo se compara con los cupos ocupados con titular que `grupos` conoce (los mismos que viajan en el
 *       aviso). Si hay MENOS, el periodo esta incompleto (sin ninguna o con cobertura parcial) y se le vuelve a publicar
 *       {@code grupos.periodo_abierto} ({@link PeriodosPorReconciliar#reavisar}): el consumidor de `aportes` genera solo las
 *       que faltan (unicidad periodo + cupo), una sola vez.
 *   <li>R8-21: si alcanza, el periodo queda CONFIRMADO con esa cantidad ({@link PeriodosPorReconciliar#confirmar}) y la
 *       vuelta siguiente no vuelve a preguntar por el, salvo que cambie su numero de cupos ocupados. En regimen, una vuelta
 *       hace cero llamadas: el costo no crece con la historia.
 * </ul>
 *
 * <p>Recorre por lotes en orden de id (keyset): nunca carga todo; cada lote empieza despues del ultimo id visto, asi que la
 * vuelta termina. Plazo de la vuelta (R8-21): se mide, y si se agota se corta ORDENADAMENTE entre dos periodos
 * ({@code cortada}): lo que quedo sin confirmar lo toma la vuelta siguiente, porque lo confirmado ya no vuelve a aparecer.
 * Sin transaccion propia: la pregunta HTTP va fuera de toda transaccion (invariante 6); leer el lote, re-avisar y confirmar
 * son transacciones cortas.
 *
 * <p>R8-19: «aportes no contesto» no es «incompleto» ni «completo»: se cuenta aparte ({@code sinRespuesta}), no se marca
 * nada y el trabajo deja la vuelta en ERROR.
 */
@Service
public class ReconciliacionDeCuotas {

    private static final Logger LOG = LoggerFactory.getLogger(ReconciliacionDeCuotas.class);

    private final PeriodosPorReconciliar periodos;
    private final CuotasDelPeriodo cuotas;
    private final int tamanoDeLote;
    private final Duration margen;
    private final Duration plazo;

    /**
     * Lo que dejo una vuelta. {@code consultas} son las llamadas a `aportes` (las que R8-21 acota); {@code incompletos} es la
     * senal de alerta: periodos ABIERTO con menos cuotas que cupos ocupados; {@code confirmados}, los que quedaron marcados;
     * {@code cortada}, si el plazo la detuvo antes de terminar; {@code duracion}, lo que tardo.
     */
    public record Vuelta(
            int consultas,
            int incompletos,
            int reavisados,
            int confirmados,
            int sinRespuesta,
            boolean cortada,
            Duration duracion) {}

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
        long inicio = System.nanoTime();
        long vence = inicio + plazo.toNanos();
        UUID desde = new UUID(0L, 0L);
        int consultas = 0;
        int incompletos = 0;
        int reavisados = 0;
        int confirmados = 0;
        int sinRespuesta = 0;
        boolean cortada = false;
        recorrido:
        while (true) {
            List<PorReconciliar> lote = periodos.lote(desde, tamanoDeLote, margen.toSeconds(), traza);
            if (lote.isEmpty()) {
                break;
            }
            for (PorReconciliar p : lote) {
                if (System.nanoTime() > vence) {
                    cortada = true;
                    break recorrido;
                }
                consultas++;
                var generadas = cuotas.generadas(p.periodoId());
                if (generadas.isEmpty()) {
                    sinRespuesta++;
                } else if (generadas.get() < p.esperados()) {
                    incompletos++;
                    boolean reavisado = periodos.reavisar(p.periodoId(), traza);
                    if (reavisado) reavisados++;
                    // Solo ids y conteos: nunca montos ni personas (regla 90.2.1).
                    LOG.warn(
                            "R8-20 · periodo {} ABIERTO con {} de {} cuotas en aportes: re-aviso {}",
                            p.periodoId(),
                            generadas.get(),
                            p.esperados(),
                            reavisado ? "publicado" : "omitido (ya no esta ABIERTO)");
                } else if (periodos.confirmar(p.periodoId(), p.esperados(), traza)) {
                    confirmados++;
                }
            }
            desde = lote.getLast().periodoId();
        }
        return new Vuelta(
                consultas,
                incompletos,
                reavisados,
                confirmados,
                sinRespuesta,
                cortada,
                Duration.ofNanos(System.nanoTime() - inicio));
    }
}
