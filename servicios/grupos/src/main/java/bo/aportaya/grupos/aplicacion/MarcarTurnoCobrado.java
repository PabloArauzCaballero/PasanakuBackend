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
 * {@code entregas.turno_entregado}: el banco confirmo la entrega, asi que el turno queda {@code COBRADO} y su periodo
 * {@code LIQUIDADO}. Antes nadie escribia esos estados: ningun grupo terminaba y quien ya habia cobrado figuraba como si no.
 *
 * <ul>
 *   <li><b>Una sola vez</b>: la marca {@code evento_consumido} va en la misma transaccion, y un turno ya cobrado no cambia
 *       aunque el aviso llegue con otro identificador (el completado de lo ya pasado).
 *   <li><b>Sin adivinar</b>: el turno, el periodo y el grupo del aviso tienen que ser los de {@code grupos}. Si no, se rechaza
 *       SIN marcar: el reintento lo aplica si era una carrera, y si no queda en la cola de fallidos a la vista.
 *   <li><b>No cierra el grupo</b>: eso lo decide {@link CierreDelCicloDelGrupo} en su vuelta.
 * </ul>
 */
@Service
public class MarcarTurnoCobrado {

    public static final String CONSUMIDOR = "grupos.turno-entregado";

    /** El proceso que marca: fijo y propio, para poder leerlo en el registro. */
    static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-0000000000c2");

    public enum Resultado {
        APLICADO,
        DUPLICADO,
        YA_COBRADO,
        /** El banco ya habia devuelto esa entrega: el aviso de la devolucion llego primero. */
        YA_DEVUELTO
    }

    public record TurnoEntregado(
            UUID eventoId,
            UUID correlationId,
            UUID grupoId,
            UUID periodoId,
            UUID turnoId,
            UUID participanteId,
            UUID entregaId,
            OffsetDateTime entregadoEn) {}

    private final Datos datos;
    private final TurnoRepositorio turnos;
    private final Consumidos consumidos = new Consumidos("grupos");

    public MarcarTurnoCobrado(Datos datos, TurnoRepositorio turnos) {
        this.datos = datos;
        this.turnos = turnos;
    }

    @Transactional
    public Resultado procesar(TurnoEntregado aviso) {
        var ctx = ContextoSesion.deSistema(
                PROCESO, new Traza(aviso.correlationId().toString()));
        return datos.conContexto(ctx, dsl -> {
            if (!consumidos.registrar(dsl, aviso.eventoId(), CONSUMIDOR)) {
                return Resultado.DUPLICADO;
            }
            String estado = turnos.bloquear(dsl, aviso.turnoId(), aviso.periodoId(), aviso.grupoId())
                    .orElseThrow(() -> new IllegalStateException(
                            "El turno " + aviso.turnoId() + " no es de ese periodo y grupo: no se marca nada"));
            turnos.completarSiYaHabiaCobrado(dsl, aviso.turnoId());
            // Tambien si ya figuraba cobrado: es la entrega nueva, y la devolucion de la anterior no la puede deshacer.
            if (!turnos.cobrar(dsl, aviso.turnoId(), aviso.entregaId(), aviso.participanteId(), aviso.entregadoEn())) {
                return Resultado.YA_DEVUELTO;
            }
            // Queda anotado QUIEN cobro: si ya se habia retirado, no recibe ademas la devolucion de lo que aporto.
            consumidos.registrar(dsl, aviso.participanteId(), TurnoRepositorio.MARCA_DE_COBRO);
            boolean nuevo = !"COBRADO".equals(estado);
            if (!turnos.liquidarPeriodo(dsl, aviso.periodoId())) {
                throw new IllegalStateException(
                        "El periodo " + aviso.periodoId() + " no estaba abierto ni liquidado: no se marca nada");
            }
            return nuevo ? Resultado.APLICADO : Resultado.YA_COBRADO;
        });
    }
}
