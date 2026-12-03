package bo.aportaya.grupos.aplicacion;

import bo.aportaya.grupos.infraestructura.CalendarioDelGrupoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * La mitad LOCAL de la reconciliacion de cuotas (R8-18): leer un lote de periodos ABIERTO por confirmar, volver a avisar
 * uno o dejarlo confirmado (R8-21). Cada metodo
 * es su propia transaccion corta: la pregunta a `aportes` va afuera (invariante 6), en {@link ReconciliacionDeCuotas}.
 */
@Service
public class PeriodosPorReconciliar {

    /** El proceso de la reconciliacion: fijo y propio, para leerlo en el registro. */
    static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-0000000000b6");

    private final Datos datos;
    private final CalendarioDelGrupoRepositorio calendario;
    private final Reloj reloj;
    private final Outbox outbox;

    public PeriodosPorReconciliar(Datos datos, CalendarioDelGrupoRepositorio calendario, Reloj reloj, Outbox outbox) {
        this.datos = datos;
        this.calendario = calendario;
        this.reloj = reloj;
        this.outbox = outbox;
    }

    @Transactional(readOnly = true)
    public List<CalendarioDelGrupoRepositorio.PorReconciliar> lote(
            UUID desde, int tamano, long margenSegundos, Traza traza) {
        return datos.conContexto(
                ContextoSesion.deSistema(PROCESO, traza),
                dsl -> calendario.abiertosParaReconciliar(dsl, desde, tamano, margenSegundos));
    }

    /**
     * R8-21 · deja la marca de que `aportes` tiene las {@code esperados} cuotas de este periodo: la vuelta siguiente no
     * vuelve a preguntar por el mientras no cambie su cantidad de cupos ocupados. {@code false} si ya no esta ABIERTO.
     */
    @Transactional
    public boolean confirmar(UUID periodoId, int esperados, Traza traza) {
        return datos.conContexto(
                ContextoSesion.deSistema(PROCESO, traza),
                dsl -> calendario.confirmarCuotas(
                        dsl, periodoId, esperados, reloj.ahora().atOffset(ZoneOffset.UTC)));
    }

    /**
     * Vuelve a publicar {@code grupos.periodo_abierto} de un periodo que sigue ABIERTO y al que `aportes` le cuenta menos cuotas que cupos ocupados (R8-20).
     * Mismo evento y mismo pacto que la apertura: el consumidor es idempotente (marca por id y unicidad periodo + cupo), asi
     * que un re-aviso de mas no crea nada. {@code false} si el periodo ya no esta ABIERTO.
     */
    @Transactional
    public boolean reavisar(UUID periodoId, Traza traza) {
        return datos.conContexto(ContextoSesion.deSistema(PROCESO, traza), dsl -> {
            if (!calendario.sigueAbierto(dsl, periodoId)) {
                return false;
            }
            PublicacionDePeriodoAbierto.emitir(
                    dsl, outbox, periodoId, reloj.ahora().atOffset(ZoneOffset.UTC), UUID.fromString(traza.id()));
            return true;
        });
    }
}
