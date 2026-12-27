package bo.aportaya.plataforma.mensajeria;

import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * R12-02 (REV-12) · el punto de invocacion del reproceso de la cola muerta, SIN exponer nada por HTTP.
 *
 * <p>Se corre la MISMA imagen del servicio como proceso de una vez, con {@code aportaya.kafka.reproceso.topico}: reprocesa
 * la DLT de ese topico, deja en el log cuantos republico y cuantos estaciono, y termina (codigo 0 si no estaciono nada,
 * 3 si estaciono alguno). El procedimiento esta en {@code docs/operacion/reproceso-cola-muerta.md}. Lo invoca operaciones
 * con acceso al host — el mismo control que ya protege el despliegue —; no hay endpoint que abrir ni proteger.
 */
public class ReprocesoPorArranque implements ApplicationRunner {

    private static final Logger BITACORA = LoggerFactory.getLogger(ReprocesoPorArranque.class);

    private final ReprocesoDeColaMuerta reproceso;
    private final String topico;
    private final Duration tope;
    private final boolean salir;
    private final ConfigurableApplicationContext contexto;

    public ReprocesoPorArranque(
            ReprocesoDeColaMuerta reproceso,
            String topico,
            Duration tope,
            boolean salir,
            ConfigurableApplicationContext contexto) {
        this.reproceso = reproceso;
        this.topico = topico;
        this.tope = tope;
        this.salir = salir;
        this.contexto = contexto;
    }

    @Override
    public void run(ApplicationArguments argumentos) throws Exception {
        if (!topico.matches("aportaya\\.[a-z_]+\\.[a-z_]+(\\.atrasados)?")) {
            throw new IllegalArgumentException("aportaya.kafka.reproceso.topico no es un topico de negocio de la casa");
        }
        BITACORA.warn("reproceso de cola muerta pedido por operaciones: {} (tope {})", topico, tope);
        var resultado = reproceso.reprocesar(topico, tope);
        BITACORA.warn(
                "reproceso de cola muerta terminado: {} republicado(s), {} estacionado(s) en {}{}",
                resultado.republicados(),
                resultado.estacionados(),
                topico,
                ConfiguracionMensajeria.SUFIJO_COLA_MUERTA);
        if (salir) {
            int codigo = resultado.estacionados() > 0 ? 3 : 0;
            System.exit(SpringApplication.exit(contexto, () -> codigo));
        }
    }
}
