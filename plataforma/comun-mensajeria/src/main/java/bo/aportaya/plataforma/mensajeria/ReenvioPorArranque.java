package bo.aportaya.plataforma.mensajeria;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * El punto de invocacion de {@link ReenvioDeAtrasados}, SIN exponer nada por HTTP: la misma imagen del servicio, como
 * proceso de una vez, igual que {@link ReprocesoPorArranque}. Termina con 0 si lo hizo y con 3 si no se podia o se corto. El
 * procedimiento esta en {@code docs/operacion/asentar-atrasados.md}.
 */
public class ReenvioPorArranque implements ApplicationRunner {

    /** CONTAR no cambia nada y es el primer paso siempre: PUBLICAR pide el numero que mostro. */
    public enum Accion {
        CONTAR,
        PUBLICAR
    }

    private static final Logger BITACORA = LoggerFactory.getLogger(ReenvioPorArranque.class);
    private static final int NO_SE_PUDO = 3;

    private final ReenvioDeAtrasados reenvio;
    private final Accion accion;
    private final ReenvioDeAtrasados.Pedido pedido;
    private final int cantidad;
    private final String persona;
    private final String motivo;
    private final boolean salir;
    private final ConfigurableApplicationContext contexto;

    public ReenvioPorArranque(
            ReenvioDeAtrasados reenvio,
            Accion accion,
            ReenvioDeAtrasados.Pedido pedido,
            int cantidad,
            String persona,
            String motivo,
            boolean salir,
            ConfigurableApplicationContext contexto) {
        this.reenvio = reenvio;
        this.accion = accion;
        this.pedido = pedido;
        this.cantidad = cantidad;
        this.persona = persona;
        this.motivo = motivo;
        this.salir = salir;
        this.contexto = contexto;
    }

    @Override
    public void run(ApplicationArguments argumentos) {
        int codigo = correr();
        if (salir) {
            System.exit(SpringApplication.exit(contexto, () -> codigo));
        }
    }

    int correr() {
        try {
            return accion == Accion.PUBLICAR ? publicar() : contar();
        } catch (ReenvioDeAtrasados.NoSePuede e) {
            BITACORA.warn("atrasados {}: NO se hizo, {}", accion, e.getMessage());
            return NO_SE_PUDO;
        }
    }

    private int contar() {
        var c = reenvio.contar(pedido);
        c.porTipo().forEach((tipo, n) -> BITACORA.warn("atrasados CONTAR: {} de {}", n, tipo));
        BITACORA.warn("atrasados CONTAR: {} en total, de {} a {}", c.total(), pedido.desde(), pedido.hasta());
        c.faltaDesdeElCorte()
                .ifPresent(n -> BITACORA.warn(
                        "atrasados CONTAR: hay una corrida igual que se corto; PUBLICAR la sigue y manda los {} que faltan",
                        n));
        return 0;
    }

    private int publicar() {
        var r = reenvio.publicar(pedido, cantidad, persona, motivo);
        if (!r.terminada()) {
            BITACORA.error(
                    "atrasados PUBLICAR: la corrida {} se CORTO despues de {}; volver a correr lo mismo la sigue",
                    r.corrida(),
                    r.publicados());
            return NO_SE_PUDO;
        }
        BITACORA.warn("atrasados PUBLICAR: corrida {} terminada, {} publicado(s)", r.corrida(), r.publicados());
        return 0;
    }
}
