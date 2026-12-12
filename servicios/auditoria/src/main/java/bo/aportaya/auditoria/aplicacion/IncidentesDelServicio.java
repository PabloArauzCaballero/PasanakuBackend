package bo.aportaya.auditoria.aplicacion;

import bo.aportaya.auditoria.dominio.IncidenteOperativo;
import bo.aportaya.auditoria.infraestructura.IncidentesDelServicioRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The most recent incidents of a service, read in its own short read-only transaction with the session context. How
 * many is configuration ({@code aportaya.salud.incidentes-en-ficha}), capped by the contract's {@code maxItems}.
 */
@Service
public class IncidentesDelServicio {

    private final Datos datos;
    private final IncidentesDelServicioRepositorio repositorio;
    private final int limite;

    public IncidentesDelServicio(
            Datos datos,
            IncidentesDelServicioRepositorio repositorio,
            @Value("${aportaya.salud.incidentes-en-ficha}") int limite) {
        if (limite < 1) {
            throw new IllegalArgumentException(
                    "aportaya.salud.incidentes-en-ficha tiene que ser al menos 1: " + limite);
        }
        this.datos = datos;
        this.repositorio = repositorio;
        this.limite = limite;
    }

    @Transactional(readOnly = true)
    public List<IncidenteOperativo> recientes(String servicio, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> repositorio.recientes(dsl, servicio, limite));
    }
}
