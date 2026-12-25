package bo.aportaya.identidad;

import bo.aportaya.identidad.aplicacion.AvisoDeAcceso;
import bo.aportaya.plataforma.mensajeria.Outbox;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

/** El aviso de acceso para armar un caso de uso a mano: el outbox de identidad y metricas en memoria, propias de la prueba. */
public final class Avisos {

    private Avisos() {}

    public static AvisoDeAcceso deIdentidad() {
        return new AvisoDeAcceso(new Outbox("identidad"), new SimpleMeterRegistry());
    }
}
