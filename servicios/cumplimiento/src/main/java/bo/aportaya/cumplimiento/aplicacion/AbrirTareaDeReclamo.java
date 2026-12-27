package bo.aportaya.cumplimiento.aplicacion;

import bo.aportaya.cumplimiento.dominio.PlazoDelReclamo;
import bo.aportaya.cumplimiento.infraestructura.ReclamoRepositorio;
import bo.aportaya.cumplimiento.infraestructura.TareaDeReclamoRepositorio;
import bo.aportaya.cumplimiento.infraestructura.TareaDeReclamoRepositorio.Nueva;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CalendarioHabil;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-52 · se rechazo una devolucion pedida por un reclamo (de una comision o el reembolso de una cuota): queda una tarea para quien los atiende (R-CON-09). No reabre el reclamo ni
 * le contesta a la persona: eso lo decide alguien.
 */
@Service
public class AbrirTareaDeReclamo {

    static final String CONSUMIDOR = "cumplimiento.devolucion-rechazada";
    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000052");

    private final Datos datos;
    private final Consumidos consumidos = new Consumidos("cumplimiento");
    private final ReclamoRepositorio reclamos;
    private final TareaDeReclamoRepositorio tareas;
    private final CalendarioHabil calendario;
    private final int diasHabiles;

    public AbrirTareaDeReclamo(
            Datos datos,
            ReclamoRepositorio reclamos,
            TareaDeReclamoRepositorio tareas,
            CalendarioHabil calendario,
            @Value("${aportaya.reclamos.dias-habiles-de-tarea}") int diasHabiles) {
        this.datos = datos;
        this.reclamos = reclamos;
        this.tareas = tareas;
        this.calendario = calendario;
        this.diasHabiles = diasHabiles;
    }

    /** @return {@code false} si ese aviso, o esa devolucion, ya habia dejado su tarea. */
    @Transactional
    public boolean abrir(DevolucionRechazada e) {
        var ctx = ContextoSesion.deSistema(PROCESO, new Traza(e.correlationId().toString()));
        return datos.conContexto(ctx, dsl -> {
            if (!consumidos.registrar(dsl, e.eventoId(), CONSUMIDOR)) {
                return false;
            }
            if (reclamos.porId(dsl, e.reclamoId()).isEmpty()) {
                // Sin marcar nada: el mensaje termina en la cola de los que no se pudieron procesar, donde alguien lo
                // ve.
                throw new IllegalArgumentException(
                        "La devolucion " + e.devolucionId() + " nombra un reclamo que no existe");
            }
            return tareas.crear(
                    dsl,
                    new Nueva(
                            e.reclamoId(),
                            e.origenClase(),
                            e.devolucionId(),
                            e.motivo(),
                            e.retirada(),
                            e.rechazadaPor(),
                            e.rechazadaEn(),
                            // Desde el rechazo y no desde que llego el aviso: un atraso nuestro no regala dias.
                            PlazoDelReclamo.vence(e.rechazadaEn(), diasHabiles, calendario)));
        });
    }

    public record DevolucionRechazada(
            UUID eventoId,
            UUID correlationId,
            UUID devolucionId,
            UUID reclamoId,
            String motivo,
            boolean retirada,
            UUID rechazadaPor,
            OffsetDateTime rechazadaEn,
            String origenClase) {

        /** La devolucion de una comision, el primer origen que hubo. */
        public DevolucionRechazada(
                UUID eventoId,
                UUID correlationId,
                UUID devolucionId,
                UUID reclamoId,
                String motivo,
                boolean retirada,
                UUID rechazadaPor,
                OffsetDateTime rechazadaEn) {
            this(
                    eventoId,
                    correlationId,
                    devolucionId,
                    reclamoId,
                    motivo,
                    retirada,
                    rechazadaPor,
                    rechazadaEn,
                    "COMISION");
        }
    }
}
