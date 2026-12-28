package bo.aportaya.plataforma.web;

import bo.aportaya.plataforma.dominio.Ids;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.web.errores.TraduccionDeRestricciones;
import bo.aportaya.plataforma.web.idempotencia.FiltroDeIdempotenciaPersistida;
import bo.aportaya.plataforma.web.idempotencia.Idempotencia;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;

/**
 * Lo que un servicio da por sentado, cableado de una vez.
 *
 * <p>No hay ningun archivo donde registrar el servicio: cada uno es un proceso y
 * nadie lo anota en una lista. Es el conflicto numero uno del plan de carriles,
 * eliminado por construccion.
 *
 * <p>El relevo del outbox ({@code ConfiguracionMensajeria}, comun-mensajeria) NO se importa desde aca:
 * es una auto-configuracion propia que corre despues de la de Kafka. Importada desde esta clase no veia el
 * {@code KafkaTemplate} y el relevo no existia (carril G).
 */
@Configuration
@ComponentScan("bo.aportaya.plataforma.web")
public class ConfiguracionComunWeb {

    @Bean
    @ConditionalOnMissingBean
    public TraduccionDeRestricciones traduccionDeRestricciones() {
        return TraduccionDeRestricciones.cargar();
    }

    /**
     * El {@link Reloj} inyectado (no {@code OffsetDateTime.now()} adentro): es lo que
     * permite que {@code IdempotenciaRepositorioTest} pare el tiempo para probar
     * "expirada" sin un {@code Thread.sleep}, y lo mismo en cualquier prueba que declare
     * el suyo (gana por {@code @ConditionalOnMissingBean}, ver mas abajo).
     *
     * <p>{@code aportaya.idempotencia.vigencia} (default {@code PT24H}, H1.S2.M1): cuanto
     * dura una reserva antes de poder reemplazarse como si no existiera. Es config y no una
     * constante en {@code Idempotencia} porque el plazo razonable no es el mismo para un
     * pago que para un sorteo de turnos, y cambiar una circular no puede exigir desplegar
     * codigo nuevo (invariante 10, la misma razon de {@code SinUmbralLiteral}).
     */
    @Bean
    @ConditionalOnMissingBean
    public Idempotencia idempotencia(
            @Value("${aportaya.esquema}") String esquema,
            Reloj reloj,
            @Value("${aportaya.idempotencia.vigencia:PT24H}") Duration vigencia) {
        return new Idempotencia(esquema, reloj, vigencia);
    }

    /** Cuantos pedidos con archivos se reciben a la vez (condicion 127): en todo servicio, tenga o no idempotencia. */
    @Bean
    public org.springframework.boot.web.servlet.FilterRegistrationBean<
                    bo.aportaya.plataforma.web.subidas.FiltroDeRecepcion>
            filtroDeRecepcion(
                    @Value("${spring.servlet.multipart.max-request-size:10MB}")
                            org.springframework.util.unit.DataSize pedidoMaximo,
                    @org.springframework.beans.factory.annotation.Qualifier("handlerExceptionResolver")
                            org.springframework.web.servlet.HandlerExceptionResolver errores) {
        var registro = new org.springframework.boot.web.servlet.FilterRegistrationBean<>(
                new bo.aportaya.plataforma.web.subidas.FiltroDeRecepcion(
                        bo.aportaya.plataforma.dominio.CupoDeMemoria.deRecepcion(), pedidoMaximo.toBytes(), errores));
        registro.setOrder(bo.aportaya.plataforma.web.subidas.FiltroDeRecepcion.ORDEN);
        return registro;
    }

    /**
     * {@code Idempotency-Key} persistida (F1.L5.M09): solo en los servicios que la prenden con
     * {@code aportaya.idempotencia.persistida=true} y que tienen {@code respuesta_idempotente} en su esquema.
     */
    @Bean
    @ConditionalOnProperty(name = "aportaya.idempotencia.persistida", havingValue = "true")
    public org.springframework.boot.web.servlet.FilterRegistrationBean<FiltroDeIdempotenciaPersistida>
            filtroDeIdempotenciaPersistida(
                    Idempotencia idempotencia,
                    bo.aportaya.plataforma.datos.Datos datos,
                    bo.aportaya.plataforma.datos.TransaccionAparte aparte,
                    bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion sesion,
                    @org.springframework.beans.factory.annotation.Qualifier("handlerExceptionResolver")
                            org.springframework.web.servlet.HandlerExceptionResolver errores,
                    // Por nombre: actuator trae otro mapa de rutas del mismo tipo.
                    @org.springframework.beans.factory.annotation.Qualifier("requestMappingHandlerMapping")
                            org.springframework.beans.factory.ObjectProvider<
                                            org.springframework.web.servlet.mvc.method.annotation
                                                    .RequestMappingHandlerMapping>
                                    rutas,
                    bo.aportaya.plataforma.web.seguridad.GuardiaDePermiso guardia,
                    @Value("${aportaya.idempotencia.campos-que-autorizan:}") java.util.Set<String> autorizan,
                    @Value("${aportaya.idempotencia.operaciones-retomables:}") java.util.Set<String> retomables,
                    @Value("${aportaya.idempotencia.en-proceso:PT1M}") Duration enProceso,
                    @Value("${aportaya.idempotencia.llave-de-huella:}") String llaveDeHuella) {
        var registro =
                new org.springframework.boot.web.servlet.FilterRegistrationBean<>(new FiltroDeIdempotenciaPersistida(
                        idempotencia,
                        datos,
                        aparte,
                        sesion,
                        errores,
                        new bo.aportaya.plataforma.web.idempotencia.AjustesDeIdempotencia(
                                autorizan, retomables, enProceso, llaveDeHuella),
                        new bo.aportaya.plataforma.web.seguridad.PermisoAntesDeRecibir(
                                () -> rutas.getObject(), guardia)));
        // Despues de la cadena de seguridad (-100): necesita saber quien opera. Orden fijo y no «el que toque».
        registro.setOrder(FiltroDeIdempotenciaPersistida.ORDEN);
        return registro;
    }

    @Bean
    @ConditionalOnProperty(name = "aportaya.idempotencia.persistida", havingValue = "true")
    public bo.aportaya.plataforma.web.idempotencia.OperacionesRetomablesExisten operacionesRetomablesExisten(
            @Value("${aportaya.idempotencia.operaciones-retomables:}") java.util.Set<String> retomables,
            org.springframework.beans.factory.ObjectProvider<
                            org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping>
                    rutas) {
        return new bo.aportaya.plataforma.web.idempotencia.OperacionesRetomablesExisten(retomables, rutas);
    }

    /**
     * El reloj y el azar, inyectados.
     *
     * <p>Los declara esta configuracion y no {@code comun-dominio} porque ese modulo no
     * tiene Spring a proposito: es lo que permite probar los atomos en milisegundos y lo
     * que ArchUnit verifica. Los bordes se cablean donde ya vive el cableado.
     *
     * <p>{@code @ConditionalOnMissingBean} para que una prueba pueda parar el tiempo sin
     * pelear con esto: quien declare el suyo, gana.
     */
    @Bean
    @ConditionalOnMissingBean
    public Reloj reloj() {
        return Reloj.delSistema();
    }

    @Bean
    @ConditionalOnMissingBean
    public Ids ids() {
        return Ids.seguros();
    }

    /**
     * El outbox y el registro de lo consumido, atados al esquema del servicio.
     *
     * <p>Saber en que esquema escribir es la unica diferencia entre los catorce. Sale de
     * {@code aportaya.esquema}: un outbox apuntando al esquema equivocado publicaria los
     * eventos de otro servicio.
     */
    @Bean
    @ConditionalOnMissingBean
    public Outbox outbox(@Value("${aportaya.esquema}") String esquema) {
        return new Outbox(esquema);
    }

    @Bean
    @ConditionalOnMissingBean
    public Consumidos consumidos(@Value("${aportaya.esquema}") String esquema) {
        return new Consumidos(esquema);
    }
}
