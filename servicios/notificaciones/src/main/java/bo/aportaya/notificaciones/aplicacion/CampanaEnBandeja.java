package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.notificaciones.infraestructura.BandejaRepositorio;
import bo.aportaya.notificaciones.infraestructura.DestinatarioDeCampanaRepositorio.Envio;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.notificaciones.infraestructura.SupresionRepositorio;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * El aviso comercial que se le manda a una persona queda tambien en su bandeja, en el grupo de publicidad: asi lo encuentra
 * aunque el telefono no haya sonado. Uno por envio; un reintento no lo repite.
 *
 * <p>Si la persona pidio no recibir lo comercial por otro canal, no se guarda: la base rechazaria la fila (R-NOT-03).
 */
@Component
public class CampanaEnBandeja {

    private final NotificacionRepositorio notificaciones;
    private final BandejaRepositorio bandeja;
    private final SupresionRepositorio supresiones;

    public CampanaEnBandeja(
            NotificacionRepositorio notificaciones, BandejaRepositorio bandeja, SupresionRepositorio supresiones) {
        this.notificaciones = notificaciones;
        this.bandeja = bandeja;
        this.supresiones = supresiones;
    }

    void guardar(DSLContext dsl, Envio envio, OffsetDateTime ahora) {
        if (supresiones.estaSuprimidoElUsuario(dsl, envio.usuarioId(), "COMERCIAL")) {
            return;
        }
        UUID evento = bandeja.eventoComercial(dsl)
                .orElseThrow(() -> new IllegalStateException("Falta el hecho AVISO_COMERCIAL en el catalogo"));
        var registro = notificaciones.registrar(
                dsl,
                envio.usuarioId(),
                evento,
                "BAJA",
                "{}",
                "campana:" + envio.id(),
                "ENTREGADA",
                ahora,
                envio.id(),
                ahora);
        if (registro.esNueva()) {
            notificaciones.guardarEnBandeja(
                    dsl, envio.usuarioId(), registro.id(), envio.titulo(), envio.cuerpo(), envio.ruta());
        }
    }
}
