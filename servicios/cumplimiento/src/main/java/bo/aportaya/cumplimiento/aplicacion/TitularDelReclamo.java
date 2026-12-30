package bo.aportaya.cumplimiento.aplicacion;

import bo.aportaya.cumplimiento.infraestructura.ReclamoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Si un reclamo es de esa persona (R-BIL-58). Lo pregunta {@code aportes}; uno ajeno y uno inexistente contestan lo mismo. */
@Service
public class TitularDelReclamo {

    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000052");

    private final Datos datos;
    private final ReclamoRepositorio reclamos;

    public TitularDelReclamo(Datos datos, ReclamoRepositorio reclamos) {
        this.datos = datos;
        this.reclamos = reclamos;
    }

    @Transactional(readOnly = true)
    public boolean esDe(UUID reclamoId, UUID usuarioId, ContextoSesion quienPregunta) {
        // Como sistema: la politica de fila del reclamo es de su titular, y quien pregunta es otro servicio.
        var ctx = ContextoSesion.deSistema(PROCESO, quienPregunta.traza());
        return datos.conContexto(ctx, dsl -> reclamos.porId(dsl, reclamoId)
                .map(r -> r.usuarioId().equals(usuarioId))
                .orElse(false));
    }
}
