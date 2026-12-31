package bo.aportaya.plataforma.mensajeria;

import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import javax.sql.DataSource;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.provider.jdbctemplate.JdbcTemplateLockProvider;
import net.javacrumbs.shedlock.spring.annotation.EnableSchedulerLock;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * H2.S1 — lo que hace que {@link Relevo} exista de verdad en un servicio, en vez de ser
 * una clase que nadie instancia (el kill-test del encargo: insertar {@code PENDIENTE} y
 * esperar 10s — hoy se queda ahi para siempre).
 *
 * <p>{@code @EnableSchedulerLock(defaultLockAtMostFor = "PT30S")} y el {@code
 * @SchedulerLock} que ya tenia {@code Relevo.relevar()} son los que garantizan que, con
 * varias replicas, solo una corre el relevo a la vez — {@code FOR UPDATE SKIP LOCKED}
 * asume eso; sin el lock, dos relevos a la vez seria un caso mas raro de proteger, no
 * uno imposible.
 *
 * <p><b>Es una auto-configuracion y va DESPUES de la de Kafka, a proposito</b> (carril G, defecto hallado en el
 * stack real): {@code @ConditionalOnBean(KafkaTemplate)} solo ve los beans que ya se registraron. Cuando esta
 * clase llegaba por {@code @Import} desde {@code ConfiguracionComunWeb}, la auto-configuracion de Kafka (que
 * crea el {@code KafkaTemplate}) todavia no habia corrido, la condicion daba falso y el {@link Relevo} no
 * existia en NINGUN servicio: los eventos se quedaban en {@code PENDIENTE} con cero intentos para siempre. Los
 * tests no lo veian porque ponian el {@code KafkaTemplate} como configuracion de usuario. El orden lo fija
 * {@code afterName} y la carga el archivo {@code META-INF/spring/...AutoConfiguration.imports} de este modulo.
 */
@AutoConfiguration(
        after = ConfiguracionDeHilos.class,
        afterName = "org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration")
@EnableScheduling
@EnableSchedulerLock(defaultLockAtMostFor = "PT30S")
public class ConfiguracionMensajeria {

    /**
     * Propagacion automatica de trazas en todo @KafkaListener: extrae trace_id
     * de la cabecera de Kafka y lo coloca en el MDC de SLF4J durante la ejecucion.
     */
    @Bean
    @ConditionalOnMissingBean
    public InterceptorDeTrazaKafka interceptorDeTrazaKafka() {
        return new InterceptorDeTrazaKafka();
    }

    /**
     * B-13 · manejo de errores de los consumidores de Kafka: reintento con espera exponencial y TOPE, y al agotarse
     * el mensaje va a la cola muerta {@code <topico>.DLT} en vez de descartarse.
     *
     * <p>Antes: {@code ExponentialBackOff(1000, 2.0)} con {@code maxElapsedTime=10s} y sin recuperador — a los diez
     * segundos el contenedor solo dejaba una linea de log y seguia: un aporte cuyo consumidor fallaba se perdia en
     * silencio. Ahora el mensaje fallido se republica, con sus cabeceras (incluida {@code trace_id}) y las del motivo
     * que agrega Spring ({@code kafka_dlt-*}), en un topico donde alguien puede mirarlo y reprocesarlo.
     *
     * <ul>
     *   <li><b>Tope</b>: {@code aportaya.kafka.reintentos.maximo} reintentos (6 por omision), espera inicial
     *       {@code espera-inicial} (1 s), multiplicador 2 y techo por espera {@code espera-maxima} (30 s): unos 61 s en
     *       total, bastante menos que {@code max.poll.interval.ms} (300 s) para no expulsar al consumidor del grupo.
     *   <li><b>Lo ilegible no se reintenta</b>: los consumidores de la casa rechazan un mensaje mal formado con
     *       {@link IllegalArgumentException}; reintentarlo seis veces no lo arregla, va directo a la DLT.
     *   <li><b>Particion de la DLT</b>: -1, la elige el productor. La DLT nace con una sola particion si el broker la
     *       crea solo; copiar la particion de origen fallaria en un topico con mas de una.
     * </ul>
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnBean(KafkaTemplate.class)
    public org.springframework.kafka.listener.CommonErrorHandler manejadorDeErroresKafka(
            // <?, ?> y no <Object, Object>: Spring inyecta por tipo GENERICO, y una plantilla declarada con otros
            // tipos (la de un servicio, la de una prueba) no casaria. El recuperador solo reenvia el registro tal cual.
            KafkaTemplate<?, ?> kafka,
            org.springframework.beans.factory.ObjectProvider<MeterRegistry> metricas,
            @Value("${aportaya.kafka.reintentos.maximo:6}") int maximo,
            @Value("${aportaya.kafka.reintentos.espera-inicial:PT1S}") Duration esperaInicial,
            @Value("${aportaya.kafka.reintentos.espera-maxima:PT30S}") Duration esperaMaxima) {
        var colaMuerta = new org.springframework.kafka.listener.DeadLetterPublishingRecoverer(
                kafka,
                (registro, error) ->
                        new org.apache.kafka.common.TopicPartition(registro.topic() + SUFIJO_COLA_MUERTA, -1));
        var espera = new org.springframework.kafka.support.ExponentialBackOffWithMaxRetries(maximo);
        espera.setInitialInterval(esperaInicial.toMillis());
        espera.setMultiplier(2.0);
        espera.setMaxInterval(esperaMaxima.toMillis());
        var manejador = new org.springframework.kafka.listener.DefaultErrorHandler(
                new AvisoDeColaMuerta(colaMuerta, metricas.getIfAvailable()), espera);
        manejador.addNotRetryableExceptions(IllegalArgumentException.class);
        return manejador;
    }

    /**
     * B-13 · lo que queda en la cola muerta se puede reprocesar ({@link ReprocesoDeColaMuerta}): lo invoca operaciones
     * cuando la causa ya se corrigio. Sin esto, la DLT era un lugar donde mirar, no de donde volver.
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnBean({KafkaTemplate.class, org.springframework.kafka.core.ConsumerFactory.class})
    public ReprocesoDeColaMuerta reprocesoDeColaMuerta(
            KafkaTemplate<?, ?> kafka,
            org.springframework.kafka.core.ConsumerFactory<?, ?> consumidores,
            org.springframework.beans.factory.ObjectProvider<MeterRegistry> metricas,
            @Value("${aportaya.kafka.reproceso.tope:3}") int tope) {
        return new ReprocesoDeColaMuerta(kafka, consumidores, tope, metricas.getIfAvailable());
    }

    /** CU-191 · los envios fallidos del outbox propio; la base se pide recien al consultar. */
    @Bean
    @ConditionalOnMissingBean
    public EnviosFallidos enviosFallidos(
            @Value("${aportaya.esquema}") String esquema,
            org.springframework.beans.factory.ObjectProvider<DSLContext> base) {
        return new EnviosFallidos(esquema, base);
    }

    /** CU-191 · leer lo que hay en las colas muertas, para la bandeja de operaciones. */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnBean(org.springframework.kafka.core.ConsumerFactory.class)
    public LectorDeColasMuertas lectorDeColasMuertas(
            org.springframework.kafka.core.ConsumerFactory<?, ?> consumidores,
            @Value("${aportaya.kafka.reproceso.tope:3}") int tope,
            @Value("${aportaya.kafka.colas-muertas.ultimos-por-particion:100}") int ultimos) {
        return new LectorDeColasMuertas(consumidores, tope, ultimos);
    }

    /** R12-02 · el reproceso como proceso de una vez ({@link ReprocesoPorArranque}); solo con la propiedad. */
    @Bean
    @ConditionalOnBean(ReprocesoDeColaMuerta.class)
    @ConditionalOnProperty(name = "aportaya.kafka.reproceso.topico")
    public ReprocesoPorArranque reprocesoPorArranque(
            ReprocesoDeColaMuerta reproceso,
            @Value("${aportaya.kafka.reproceso.topico}") String topico,
            @Value("${aportaya.kafka.reproceso.tiempo:PT2M}") Duration tope,
            @Value("${aportaya.kafka.reproceso.salir:true}") boolean salir,
            org.springframework.context.ConfigurableApplicationContext contexto) {
        return new ReprocesoPorArranque(reproceso, topico, tope, salir, contexto);
    }

    /** 166 · apartar un aviso que no sale nunca, como proceso de una vez ({@link ApartadoPorArranque}). */
    @Bean
    @ConditionalOnProperty(name = "aportaya.outbox.apartado.accion")
    public ApartadoPorArranque apartadoPorArranque(
            @Value("${aportaya.esquema}") String esquema,
            DSLContext dsl,
            @Value("${aportaya.outbox.apartado.accion}") ApartadoPorArranque.Accion accion,
            @Value("${aportaya.outbox.apartado.evento}") java.util.UUID evento,
            @Value("${aportaya.outbox.apartado.persona:}") String persona,
            @Value("${aportaya.outbox.apartado.motivo:}") String motivo,
            @Value("${aportaya.outbox.apartado.salir:true}") boolean salir,
            org.springframework.context.ConfigurableApplicationContext contexto) {
        return new ApartadoPorArranque(
                new ApartadoDeEventos(esquema, dsl), accion, evento, persona, motivo, salir, contexto);
    }

    /** Reenviar hechos viejos que Kafka ya no guarda, como proceso de una vez ({@link ReenvioPorArranque}). */
    @Bean
    @ConditionalOnBean(KafkaTemplate.class)
    @ConditionalOnProperty(name = "aportaya.outbox.atrasados.accion")
    public ReenvioPorArranque reenvioPorArranque(
            @Value("${aportaya.esquema}") String esquema,
            DSLContext dsl,
            KafkaTemplate<String, String> kafka,
            @Value("${aportaya.outbox.atrasados.permitidos:}") java.util.Set<String> permitidos,
            @Value("${aportaya.outbox.atrasados.accion}") ReenvioPorArranque.Accion accion,
            @Value("${aportaya.outbox.atrasados.tipos}") java.util.Set<String> tipos,
            @Value("${aportaya.outbox.atrasados.desde}") String desde,
            @Value("${aportaya.outbox.atrasados.hasta}") String hasta,
            @Value("${aportaya.outbox.atrasados.cantidad:-1}") int cantidad,
            @Value("${aportaya.outbox.atrasados.persona:}") String persona,
            @Value("${aportaya.outbox.atrasados.motivo:}") String motivo,
            @Value("${aportaya.outbox.atrasados.espera-por-envio:PT30S}") Duration esperaPorEnvio,
            @Value("${aportaya.outbox.atrasados.salir:true}") boolean salir,
            org.springframework.context.ConfigurableApplicationContext contexto) {
        var pedido = new ReenvioDeAtrasados.Pedido(
                tipos, java.time.OffsetDateTime.parse(desde), java.time.OffsetDateTime.parse(hasta));
        var reenvio = new ReenvioDeAtrasados(esquema, dsl, kafka, permitidos, esperaPorEnvio);
        return new ReenvioPorArranque(reenvio, accion, pedido, cantidad, persona, motivo, salir, contexto);
    }

    /**
     * R12-01 · al arrancar, cada topico que escucha el servicio tiene que tener su {@code <topico>.DLT}: con
     * {@code auto.create=false} (TEST, ensayo) un fallo sin DLT detiene el oyente entero, todos sus topicos (R12-20). Si falta, ERROR + metrica.
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnBean(org.springframework.kafka.core.KafkaAdmin.class)
    public VerificadorDeColasMuertas verificadorDeColasMuertas(
            org.springframework.kafka.core.KafkaAdmin admin,
            org.springframework.beans.factory.ObjectProvider<
                            org.springframework.kafka.config.KafkaListenerEndpointRegistry>
                    oyentes,
            org.springframework.beans.factory.ObjectProvider<MeterRegistry> metricas) {
        return new VerificadorDeColasMuertas(admin, oyentes, metricas.getIfAvailable());
    }

    /** El sufijo de la cola muerta de cada topico (convencion de Spring Kafka). */
    public static final String SUFIJO_COLA_MUERTA = ".DLT";

    /**
     * Una tabla {@code shedlock} por esquema (ya generada en {@code sql/15_infra/mensajeria.sql},
     * ADR-018/027) — nunca una compartida entre servicios, que convertiria el lock de UNO en
     * el lock de TODOS.
     */
    @Bean
    @ConditionalOnMissingBean
    public LockProvider lockProvider(DataSource dataSource, @Value("${aportaya.esquema}") String esquema) {
        return new JdbcTemplateLockProvider(JdbcTemplateLockProvider.Configuration.builder()
                .withJdbcTemplate(new JdbcTemplate(dataSource))
                .withTableName(esquema + ".shedlock")
                .build());
    }

    /**
     * Condicionado a {@code aportaya.outbox.habilitado} (default {@code true}, Q-02) y a que
     * haya un {@link KafkaTemplate}: en {@code webTest}/{@code test} (sin Kafka real) el bean
     * simplemente no se registra, en vez de fallar el arranque.
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnBean(KafkaTemplate.class)
    @ConditionalOnProperty(name = "aportaya.outbox.habilitado", havingValue = "true", matchIfMissing = true)
    public Relevo relevo(
            @Value("${aportaya.esquema}") String esquema,
            DSLContext dsl,
            KafkaTemplate<String, String> kafka,
            MeterRegistry metricas,
            org.springframework.beans.factory.ObjectProvider<BrokerDisponible> broker,
            @Value("${aportaya.outbox.intentos-maximos:10}") int intentosMaximos,
            @Value("${aportaya.outbox.backoff-base:PT1S}") Duration backoffBase,
            @Value("${aportaya.outbox.backoff-tope:PT5M}") Duration backoffTope,
            @Value("${aportaya.outbox.timeout-publicacion:PT10S}") Duration timeoutPublicacion,
            @Value("${aportaya.outbox.tiempo-por-tanda:PT15S}") Duration tiempoPorTanda) {
        return new Relevo(esquema, dsl, kafka, metricas, intentosMaximos, backoffBase, backoffTope, timeoutPublicacion)
                .conTiempoPorTanda(tiempoPorTanda)
                .conBroker(broker.getIfAvailable(() -> BrokerDisponible.SIEMPRE));
    }

    /**
     * Tableros (CU-98): el disparo diario y el relleno de los indicadores, SOLO donde el servicio declaro un
     * {@link CalculadorDeIndicadores}. Se apaga con {@code aportaya.indicadores.habilitado=false}.
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnBean(CalculadorDeIndicadores.class)
    @ConditionalOnProperty(name = "aportaya.indicadores.habilitado", havingValue = "true", matchIfMissing = true)
    public PublicacionDeIndicadores publicacionDeIndicadores(
            bo.aportaya.plataforma.datos.Datos datos,
            org.springframework.transaction.PlatformTransactionManager transacciones,
            Outbox outbox,
            java.util.List<CalculadorDeIndicadores> calculadores,
            bo.aportaya.plataforma.dominio.Reloj reloj,
            @Value("${aportaya.esquema}") String esquema,
            @Value("${aportaya.indicadores.relleno.meses:0}") int meses,
            @Value("${aportaya.indicadores.relleno.dias:0}") int dias) {
        return new PublicacionDeIndicadores(
                datos,
                new org.springframework.transaction.support.TransactionTemplate(transacciones),
                new PublicadorDeIndicadores(outbox, esquema),
                calculadores,
                reloj,
                meses,
                dias);
    }

    /** El relleno del arranque, en su propio hilo para no retener el «listo» del servicio. */
    @Bean
    @ConditionalOnBean(PublicacionDeIndicadores.class)
    public RellenoAlArrancar rellenoAlArrancar(
            PublicacionDeIndicadores publicacion, net.javacrumbs.shedlock.core.LockProvider candados) {
        return new RellenoAlArrancar(publicacion, candados);
    }
}
