package bo.aportaya.auditoria.aplicacion;

import bo.aportaya.auditoria.dominio.IncidenteOperativo;
import bo.aportaya.auditoria.infraestructura.IncidentesDelServicioRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The five most recent incidents of a service, read in its own short read-only transaction with the session context. */
@Service
public class IncidentesDelServicio {

    static final int LIMITE = 5;

    private final Datos datos;
    private final IncidentesDelServicioRepositorio repositorio;

    public IncidentesDelServicio(Datos datos, IncidentesDelServicioRepositorio repositorio) {
        this.datos = datos;
        this.repositorio = repositorio;
    }

    @Transactional(readOnly = true)
    public List<IncidenteOperativo> recientes(String servicio, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> repositorio.recientes(dsl, servicio, LIMITE));
    }
}
