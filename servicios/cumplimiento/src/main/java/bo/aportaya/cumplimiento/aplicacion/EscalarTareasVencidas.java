package bo.aportaya.cumplimiento.aplicacion;

import bo.aportaya.cumplimiento.infraestructura.GobiernoRepositorio;
import bo.aportaya.cumplimiento.infraestructura.TareasAbiertasRepositorio;
import bo.aportaya.cumplimiento.infraestructura.TareasAbiertasRepositorio.Cuentas;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Duration;
import java.time.ZoneOffset;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-52 · la tarea que vencio sin que nadie la resolviera pasa a hallazgo, una sola vez (R-CON-09), y se cuentan los reclamos
 * abiertos a los que les queda poco: entre ellos estan los que esperan que alguien autorice su devolucion (R-CON-10).
 */
@Service
public class EscalarTareasVencidas {

    private static final int TOPE = 200;

    private final Datos datos;
    private final TareasAbiertasRepositorio tareas;
    private final GobiernoRepositorio gobierno;
    private final Reloj reloj;
    private final Duration antesDeVencer;

    public EscalarTareasVencidas(
            Datos datos,
            TareasAbiertasRepositorio tareas,
            GobiernoRepositorio gobierno,
            Reloj reloj,
            @Value("${aportaya.reclamos.aviso-antes-de-vencer}") Duration antesDeVencer) {
        this.datos = datos;
        this.tareas = tareas;
        this.gobierno = gobierno;
        this.reloj = reloj;
        this.antesDeVencer = antesDeVencer;
    }

    @Transactional
    public Cuentas correr(ContextoSesion ctx) {
        var ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ctx, dsl -> {
            for (var id : tareas.avisarVencidas(dsl, ahora, TOPE)) {
                gobierno.abrirHallazgo(
                        dsl,
                        "TAR-" + id.toString().substring(0, 8),
                        "AUTOEVALUACION",
                        "Se rechazo la devolucion de un reclamo y su tarea vencio sin resolverse.",
                        "ALTA",
                        "ATENCION_AL_CONSUMIDOR",
                        ahora.toLocalDate(),
                        ahora.toLocalDate().plusDays(30));
            }
            return tareas.cuentas(dsl, ahora, ahora.plus(antesDeVencer));
        });
    }
}
