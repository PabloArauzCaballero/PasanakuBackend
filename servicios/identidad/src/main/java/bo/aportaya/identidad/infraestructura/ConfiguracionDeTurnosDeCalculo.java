package bo.aportaya.identidad.infraestructura;

import bo.aportaya.identidad.aplicacion.EntradaAutenticacion;
import bo.aportaya.identidad.dominio.ConTurno;
import bo.aportaya.identidad.dominio.TurnosDeCalculo;
import bo.aportaya.identidad.dominio.TurnosDeCalculo.Quien;
import java.time.Duration;
import java.util.Arrays;
import java.util.Objects;
import javax.sql.DataSource;
import org.aopalliance.intercept.MethodInterceptor;
import org.slf4j.LoggerFactory;
import org.springframework.aop.Advisor;
import org.springframework.aop.support.DefaultPointcutAdvisor;
import org.springframework.aop.support.annotation.AnnotationMatchingPointcut;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.boot.jdbc.metadata.DataSourcePoolMetadataProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Role;
import org.springframework.core.Ordered;

/** El tope de ingresos a la vez, comprobado contra la memoria y las conexiones que de verdad hay, y donde se aplica. */
@Configuration
class ConfiguracionDeTurnosDeCalculo {

    @Bean
    TurnosDeCalculo turnosDeCalculo(
            @Value("${aportaya.acceso.turnos.simultaneos}") int simultaneos,
            @Value("${aportaya.acceso.turnos.reservados-para-servicios}") int reservados,
            @Value("${aportaya.acceso.turnos.cola-maxima}") int cola,
            @Value("${aportaya.acceso.turnos.espera}") Duration espera,
            @Value("${aportaya.acceso.turnos.margen-de-memoria-mib}") int margenMib,
            ObjectProvider<DataSource> base,
            ObjectProvider<DataSourcePoolMetadataProvider> grupos) {
        base.ifAvailable(d -> grupos.stream()
                .map(g -> g.getDataSourcePoolMetadata(d))
                .filter(Objects::nonNull)
                .forEach(g -> exigirQueSobreUna(simultaneos, g.getMax())));
        var memoria = MemoriaParaCalculos.delProceso(margenMib);
        memoria.exigirQueEntren(simultaneos);
        LoggerFactory.getLogger(TurnosDeCalculo.class)
                .info("Ingresos a la vez: {} ({} para servicios); {}", simultaneos, reservados, memoria);
        return new TurnosDeCalculo(simultaneos, reservados, cola, espera);
    }

    static void exigirQueSobreUna(int simultaneos, int conexiones) {
        if (simultaneos >= conexiones) {
            throw new IllegalStateException(
                    "IDENTIDAD_INGRESOS_A_LA_VEZ=" + simultaneos + " tiene que ser menor que las " + conexiones
                            + " conexiones a la base: cada ingreso puede necesitar dos.");
        }
    }

    /** Va POR FUERA de la transaccion. {@code ROLE_INFRASTRUCTURE}: es lo que mira el creador de proxies de Spring. */
    @Bean
    @Role(BeanDefinition.ROLE_INFRASTRUCTURE)
    static Advisor turnoAntesDeLaTransaccion(
            ObjectProvider<TurnosDeCalculo> turnos, ObjectProvider<CuentasQueIngresan> cuentas) {
        MethodInterceptor turno = llamada -> {
            var marca = llamada.getMethod().getAnnotation(ConTurno.class);
            Quien quien = Arrays.stream(llamada.getArguments())
                            .filter(EntradaAutenticacion.class::isInstance)
                            .map(EntradaAutenticacion.class::cast)
                            .anyMatch(e -> cuentas.getObject().esDeServicio(e))
                    ? Quien.SERVICIO
                    : Quien.PERSONA;
            return turnos.getObject().con(quien, marca.conexionesDeMas(), () -> proceder(llamada));
        };
        var asesor = new DefaultPointcutAdvisor(AnnotationMatchingPointcut.forMethodAnnotation(ConTurno.class), turno);
        asesor.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return asesor;
    }

    private static Object proceder(org.aopalliance.intercept.MethodInvocation llamada) {
        try {
            return llamada.proceed();
        } catch (RuntimeException | Error propia) {
            throw propia;
        } catch (Throwable declarada) {
            throw new IllegalStateException(declarada);
        }
    }
}
