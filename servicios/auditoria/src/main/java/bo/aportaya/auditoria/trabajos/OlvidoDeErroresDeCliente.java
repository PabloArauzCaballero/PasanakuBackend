package bo.aportaya.auditoria.trabajos;

import bo.aportaya.auditoria.aplicacion.CU189RegistrarErrorDeCliente;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.ZoneOffset;
import java.util.UUID;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** CU-189 · Una vez por dia vence el detalle por sesion de los errores de los clientes. No decide nada mas. */
@Component
public class OlvidoDeErroresDeCliente {

    private static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-00000000e190");
    private static final int LOTE = 5_000;
    private static final int LOTES_POR_CORRIDA = 200;

    private final CU189RegistrarErrorDeCliente cu189;
    private final Reloj reloj;
    private final int dias;

    public OlvidoDeErroresDeCliente(
            CU189RegistrarErrorDeCliente cu189,
            Reloj reloj,
            @Value("${auditoria.errores-de-cliente.dias-de-detalle}") int dias) {
        this.cu189 = cu189;
        this.reloj = reloj;
        this.dias = dias;
    }

    @Scheduled(cron = "${auditoria.errores-de-cliente.olvido-cron}", zone = "UTC")
    @SchedulerLock(name = "auditoria.errores-de-cliente.olvido", lockAtMostFor = "PT30M")
    public void correr() {
        var limite = reloj.ahora().atOffset(ZoneOffset.UTC).minusDays(dias);
        var ctx = ContextoSesion.deSistema(PROCESO, new Traza(UUID.randomUUID().toString()));
        for (int i = 0; i < LOTES_POR_CORRIDA; i++) {
            if (cu189.olvidar(limite, LOTE, ctx) < LOTE) {
                return;
            }
        }
    }
}
