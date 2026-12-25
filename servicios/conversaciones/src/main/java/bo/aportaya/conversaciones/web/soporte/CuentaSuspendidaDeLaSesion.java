package bo.aportaya.conversaciones.web.soporte;

import bo.aportaya.conversaciones.aplicacion.soporte.CuentaSuspendida;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import org.springframework.stereotype.Component;

/** Identidad cierra las sesiones al suspender y emite las nuevas con alcance restringido: el token firmado alcanza. */
@Component
public class CuentaSuspendidaDeLaSesion implements CuentaSuspendida {

    private final SesionDeLaPeticion sesion;

    public CuentaSuspendidaDeLaSesion(SesionDeLaPeticion sesion) {
        this.sesion = sesion;
    }

    @Override
    public boolean ahora() {
        return sesion.restringida();
    }
}
