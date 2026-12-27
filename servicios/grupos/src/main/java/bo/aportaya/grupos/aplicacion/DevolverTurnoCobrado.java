package bo.aportaya.grupos.aplicacion;

import bo.aportaya.grupos.infraestructura.TurnoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@code entregas.turno_devuelto}: el banco devolvio un pago que ya habia confirmado. El turno vuelve a estar pendiente y su
 * periodo abierto: esa persona todavia no cobro, y el grupo no puede terminar como si hubiera cobrado.
 *
 * <ul>
 *   <li><b>El orden no esta garantizado</b> (son dos temas): queda anotado cuando se devolvio. Si la entrega que deshace llega
 *       despues, {@link MarcarTurnoCobrado} no la marca; si ya entro un pago mas nuevo, esta no lo deshace.
 *   <li><b>Un grupo terminado no se reabre</b>: el turno queda pendiente y el pago nuevo lo vuelve a marcar. Si ya no tiene
 *       dueño, {@link AvisarRepartoDelCierre} avisa que esa entrega no se hace de nuevo.
 *   <li><b>No mueve plata</b>: el contra-asiento y el pago nuevo son de {@code entregas} y del mayor.
 * </ul>
 */
@Service
public class DevolverTurnoCobrado {

    public static final String CONSUMIDOR = "grupos.turno-devuelto";

    /** El proceso que devuelve: fijo y propio, para poder leerlo en el registro. */
    static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-0000000000c3");

    public enum Resultado {
        APLICADO,
        APLICADO_CON_GRUPO_TERMINADO,
        DUPLICADO,
        /** Ya entro un pago mas nuevo, o la entrega que deshace todavia no llego: no hay nada que volver atras. */
        SOLO_ANOTADO
    }

    public record TurnoDevuelto(
            UUID eventoId,
            UUID correlationId,
            UUID grupoId,
            UUID periodoId,
            UUID turnoId,
            UUID ordenId,
            UUID entregaId,
            OffsetDateTime devueltoEn) {}

    private final Datos datos;
    private final TurnoRepositorio turnos;
    private final Consumidos consumidos = new Consumidos("grupos");

    public DevolverTurnoCobrado(Datos datos, TurnoRepositorio turnos) {
        this.datos = datos;
        this.turnos = turnos;
    }

    @Transactional
    public Resultado procesar(TurnoDevuelto aviso) {
        var ctx = ContextoSesion.deSistema(
                PROCESO, new Traza(aviso.correlationId().toString()));
        return datos.conContexto(ctx, dsl -> {
            if (!consumidos.registrar(dsl, aviso.eventoId(), CONSUMIDOR)) {
                return Resultado.DUPLICADO;
            }
            // El grupo primero, como el cierre del ciclo: asi ninguno decide con lo que el otro esta cambiando.
            boolean enCurso = turnos.sigueEnCurso(dsl, aviso.grupoId());
            turnos.bloquear(dsl, aviso.turnoId(), aviso.periodoId(), aviso.grupoId())
                    .orElseThrow(() -> new IllegalStateException(
                            "El turno " + aviso.turnoId() + " no es de ese periodo y grupo: no se devuelve nada"));
            turnos.completarSiYaHabiaCobrado(dsl, aviso.turnoId());
            if (!turnos.devolver(dsl, aviso.turnoId(), aviso.entregaId(), aviso.devueltoEn())) {
                return Resultado.SOLO_ANOTADO;
            }
            if (!enCurso) {
                return Resultado.APLICADO_CON_GRUPO_TERMINADO;
            }
            turnos.reabrirPeriodo(dsl, aviso.periodoId());
            return Resultado.APLICADO;
        });
    }
}
