package bo.aportaya.notificaciones;

import bo.aportaya.notificaciones.aplicacion.AdaptadoresConectados;
import bo.aportaya.notificaciones.aplicacion.MedicionDeProveedores;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

/** La medición de llamadas a proveedores con un registro propio: para las pruebas que arman el despacho a mano. */
public final class MedicionDePrueba {

    private MedicionDePrueba() {}

    public static MedicionDeProveedores nueva() {
        return new MedicionDeProveedores(
                new SimpleMeterRegistry(), new AdaptadoresConectados("simulado", false, "simulado", true));
    }
}
