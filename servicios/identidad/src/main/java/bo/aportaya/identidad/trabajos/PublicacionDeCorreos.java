package bo.aportaya.identidad.trabajos;

import bo.aportaya.identidad.aplicacion.CorreoDeContacto;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Cada pocos segundos publica los correos confirmados que falten ({@link CorreoDeContacto}). No decide nada. */
@Component
public class PublicacionDeCorreos {

    private static final Logger BITACORA = LoggerFactory.getLogger(PublicacionDeCorreos.class);
    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-0000000000d8");
    private static final UUID PRINCIPIO = new UUID(0, 0);
    private static final int TANDA = 200;

    private final CorreoDeContacto correos;

    public PublicacionDeCorreos(CorreoDeContacto correos) {
        this.correos = correos;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void avisarSiEstaApagado() {
        if (!correos.encendido()) {
            BITACORA.warn(
                    "CONTACTO_LLAVES vacia: los correos confirmados no se registran y los avisos por correo NO salen");
        }
    }

    @Scheduled(fixedDelayString = "${aportaya.contacto.intervalo:PT10S}")
    public void correr() {
        if (!correos.encendido()) {
            return;
        }
        Optional<UUID> ultimo = Optional.of(PRINCIPIO);
        while (ultimo.isPresent()) {
            ultimo = correos.publicarTanda(
                    ultimo.get(),
                    TANDA,
                    ContextoSesion.deSistema(
                            PROCESO, new Traza(UUID.randomUUID().toString())));
        }
    }
}
