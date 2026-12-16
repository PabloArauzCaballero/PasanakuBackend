package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.notificaciones.dominio.Canal;
import bo.aportaya.notificaciones.dominio.EstadoDeCanales;
import bo.aportaya.notificaciones.infraestructura.ProveedorRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * L11 · What the Mensajeria screen needs to say WHY nothing goes out: the dispatcher switched off, and per channel
 * whether there is a provider, whether its adapter is real or the simulator, and whether it is active.
 *
 * <p>It reads the same switches that wire the adapters (the e-mail one is L4's {@code ConfiguracionDeCorreo}, the push
 * one {@code ConfiguracionDePush}) and the same provider rows CU-83 routes with ({@link ProveedorRepositorio#activos}),
 * so the screen cannot tell a different story from what the dispatcher does. No credentials, URLs or variable names.
 */
@Service
public class ConsultarEstadoDeLaMensajeria {

    public record Estado(boolean despachoHabilitado, List<EstadoDeCanales.DeCanal> canales) {}

    private final Datos datos;
    private final ProveedorRepositorio proveedores;
    private final boolean despachoHabilitado;
    private final Set<Canal> reales;

    public ConsultarEstadoDeLaMensajeria(
            Datos datos,
            ProveedorRepositorio proveedores,
            @Value("${aportaya.envios.despacho.habilitado:false}") boolean despachoHabilitado,
            @Value("${aportaya.notificaciones.correo.proveedor:simulado}") String correo,
            @Value("${aportaya.notificaciones.push.habilitado:false}") boolean pushHabilitado,
            @Value("${aportaya.notificaciones.push.proveedor:simulado}") String push) {
        this.datos = datos;
        this.proveedores = proveedores;
        this.despachoHabilitado = despachoHabilitado;
        this.reales = reales(correo, pushHabilitado, push);
    }

    /** Only e-mail (Gmail API) and push (FCM/APNs) have a real adapter today; every other channel is simulated. */
    static Set<Canal> reales(String correo, boolean pushHabilitado, String push) {
        Set<Canal> reales = EnumSet.noneOf(Canal.class);
        if ("gmail_api".equals(correo == null ? "" : correo.trim())) {
            reales.add(Canal.CORREO);
        }
        String proveedorPush = push == null ? "" : push.trim();
        if (pushHabilitado && ("fcm".equals(proveedorPush) || "apns".equals(proveedorPush))) {
            reales.add(Canal.PUSH);
        }
        return reales;
    }

    @Transactional(readOnly = true)
    public Estado consultar(ContextoSesion ctx) {
        var filas = datos.conContexto(ctx, proveedores::activos);
        return new Estado(despachoHabilitado, EstadoDeCanales.de(filas, reales));
    }
}
