package bo.aportaya.identidad.trabajos;

import bo.aportaya.identidad.aplicacion.CuentasRestringidas;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.Optional;
import java.util.UUID;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Al arrancar y una vez por dia repite que cuentas siguen restringidas ({@link CuentasRestringidas}). No decide nada. */
@Component
public class RepeticionDeCuentasRestringidas {

    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-0000000000d9");
    private static final UUID PRINCIPIO = new UUID(0, 0);
    private static final int TANDA = 200;

    private final CuentasRestringidas cuentas;

    public RepeticionDeCuentasRestringidas(CuentasRestringidas cuentas) {
        this.cuentas = cuentas;
    }

    @Scheduled(initialDelayString = "PT1M", fixedDelayString = "${identidad.medidas.repetir-restringidas:PT24H}")
    public void correr() {
        var ctx = ContextoSesion.deSistema(PROCESO, new Traza(UUID.randomUUID().toString()));
        Optional<UUID> ultimo = Optional.of(PRINCIPIO);
        while (ultimo.isPresent()) {
            ultimo = cuentas.repetirTanda(ultimo.get(), TANDA, ctx);
        }
    }
}
