package bo.aportaya.grupos.aplicacion;

import bo.aportaya.grupos.dominio.DestinatariosDeAvisos;
import bo.aportaya.grupos.infraestructura.DestinatariosDeAvisosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** La respuesta a {@code notificaciones} sobre a quien avisar. Con rol de sistema: pregunta un servicio, no un titular. */
@Service
public class ConsultarDestinatariosDeAvisos {

    private final Datos datos;
    private final String zona;

    public ConsultarDestinatariosDeAvisos(Datos datos, @Value("${aportaya.zona-horaria}") String zona) {
        this.datos = datos;
        this.zona = zona;
    }

    @Transactional(readOnly = true)
    public Optional<DestinatariosDeAvisos> de(UUID grupoId, ContextoSesion ctx) {
        var sistema =
                ContextoSesion.deSistema(ctx.usuarioId(), new Traza(ctx.traza().id()));
        return datos.conContexto(sistema, dsl -> DestinatariosDeAvisosRepositorio.de(dsl, grupoId, zona));
    }
}
