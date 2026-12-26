package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.notificaciones.dominio.AdaptadorEnUso;
import bo.aportaya.notificaciones.dominio.Canal;
import bo.aportaya.notificaciones.dominio.GobiernoDeProveedor;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

/**
 * E6 · El adaptador que corre para cada proveedor en este proceso. Lee los mismos interruptores que cablean los
 * adaptadores ({@code ConfiguracionDeCorreo}, {@code ConfiguracionDePush}), con la misma regla que {@link
 * ConsultarEstadoDeLaMensajeria#reales}: las dos pantallas cuentan la misma historia.
 */
@Component
public class AdaptadoresConectados {

    private final Set<Canal> reales;
    private final AdaptadorEnUso push;
    private final boolean simuladorAdmitido;

    /** El simulador solo se puede encender donde nadie espera un mensaje de verdad: los perfiles local (TEST) y test. */
    @Autowired
    public AdaptadoresConectados(
            @Value("${aportaya.notificaciones.correo.proveedor:simulado}") String correo,
            @Value("${aportaya.notificaciones.push.habilitado:false}") boolean pushHabilitado,
            @Value("${aportaya.notificaciones.push.proveedor:simulado}") String push,
            Environment entorno) {
        this(correo, pushHabilitado, push, entorno.acceptsProfiles(Profiles.of("local", "test")));
    }

    public AdaptadoresConectados(String correo, boolean pushHabilitado, String push, boolean simuladorAdmitido) {
        this.simuladorAdmitido = simuladorAdmitido;
        this.reales = ConsultarEstadoDeLaMensajeria.reales(correo, pushHabilitado, push);
        this.push = !reales.contains(Canal.PUSH)
                ? AdaptadorEnUso.SIMULADO
                : "apns".equals(push.trim()) ? AdaptadorEnUso.APNS : AdaptadorEnUso.FCM;
    }

    public AdaptadorEnUso de(String codigo, List<String> canales) {
        if (canales.contains(Canal.IN_APP.name())) {
            return AdaptadorEnUso.BANDEJA_INTERNA;
        }
        if (GobiernoDeProveedor.CORREO_POR_ENTORNO.equals(codigo)) {
            return reales.contains(Canal.CORREO) ? AdaptadorEnUso.GMAIL_API : AdaptadorEnUso.SIN_CONECTAR;
        }
        return canales.contains(Canal.PUSH.name()) ? push : AdaptadorEnUso.SIMULADO;
    }

    /** Fuera de local y test, encender un simulador daría por enviados códigos y avisos que nadie recibe. */
    public boolean sePuedeEncender(String codigo, List<String> canales) {
        return simuladorAdmitido || de(codigo, canales).real();
    }

    public boolean correoReal() {
        return reales.contains(Canal.CORREO);
    }
}
