package bo.aportaya.identidad.trabajos;

import bo.aportaya.identidad.aplicacion.CU09FrenarRecuperacionAsistida;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Cierra las recuperaciones asistidas que nadie siguio y da de baja sus fotos (CU-09 §4b). Repetirlo no hace nada. */
@Component
@ConditionalOnProperty(
        name = "aportaya.acceso.recuperacion.emision-habilitada",
        havingValue = "true",
        matchIfMissing = true)
public class VencimientoDeRecuperacionesAsistidas {

    private final CU09FrenarRecuperacionAsistida recuperaciones;

    public VencimientoDeRecuperacionesAsistidas(CU09FrenarRecuperacionAsistida recuperaciones) {
        this.recuperaciones = recuperaciones;
    }

    @Scheduled(fixedDelayString = "${aportaya.acceso.recuperacion.intervalo-de-vencimiento:PT1H}")
    public void vencer() {
        recuperaciones.vencer(new Traza(UUID.randomUUID().toString()));
    }
}
