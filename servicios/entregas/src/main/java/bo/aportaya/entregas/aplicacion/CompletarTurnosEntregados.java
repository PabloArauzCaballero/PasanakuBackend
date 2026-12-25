package bo.aportaya.entregas.aplicacion;

import bo.aportaya.entregas.infraestructura.TurnosEntregadosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lo ya pasado: entregas hechas antes de que existiera {@code entregas.turno_entregado}. Emite el aviso que falto, una vez por
 * entrega; {@code grupos} lo aplica igual que uno nuevo. No mueve plata ni toca la entrega.
 */
@Service
public class CompletarTurnosEntregados {

    /** El proceso que completa: fijo y propio, para poder leerlo en el registro. */
    static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-0000000000e7");

    private final Datos datos;
    private final TurnosEntregadosRepositorio entregas;
    private final Outbox outbox;
    private final Reloj reloj;

    public CompletarTurnosEntregados(Datos datos, TurnosEntregadosRepositorio entregas, Outbox outbox, Reloj reloj) {
        this.datos = datos;
        this.entregas = entregas;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    /** @return cuantos avisos salieron en esta vuelta; cero cuando no queda ninguno. */
    @Transactional
    public int completar(int tanda, Traza traza) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        UUID correlacion = UUID.fromString(traza.id());
        return datos.conContexto(ContextoSesion.deSistema(PROCESO, traza), dsl -> {
            var pendientes = entregas.sinAviso(dsl, TurnoEntregado.TIPO, tanda);
            pendientes.forEach(e -> TurnoEntregado.emitir(dsl, outbox, e, ahora, correlacion));
            return pendientes.size();
        });
    }
}
