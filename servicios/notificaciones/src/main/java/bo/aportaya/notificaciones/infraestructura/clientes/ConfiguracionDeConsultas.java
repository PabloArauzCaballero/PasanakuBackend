package bo.aportaya.notificaciones.infraestructura.clientes;

import bo.aportaya.notificaciones.dominio.puertos.AportesParaAvisos;
import bo.aportaya.notificaciones.dominio.puertos.DeQuienEsElReclamo;
import bo.aportaya.notificaciones.dominio.puertos.GruposParaAvisos;
import bo.aportaya.notificaciones.dominio.puertos.PermisosDeAvisosComerciales;
import bo.aportaya.notificaciones.dominio.puertos.PermisosVigentes;
import bo.aportaya.notificaciones.dominio.puertos.PersonasALasQueLesRige;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicioConfigurada;
import java.net.URI;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

/**
 * D-16 · los clientes con que notificaciones le pregunta a los dueños (grupos, aportes, identidad,
 * nucleo-financiero). Los adaptadores existen siempre; la CREDENCIAL solo cuando las consultas están encendidas
 * ({@code aportaya.notificaciones.consultas.habilitado}). Apagadas (por omisión, porque los endpoints del productor
 * todavía no existen) la credencial es {@link CredencialDeServicio#ninguna()} y toda consulta falla cerrada sin salir.
 * Encendidas, la cuenta de servicio {@code SERVICIO_NOTIFICACIONES} es OBLIGATORIA: sin sus variables el proceso no
 * arranca (regla 90.3.4), no hay valor por omisión para un secreto.
 */
@Configuration
public class ConfiguracionDeConsultas {

    @Bean
    ResilienciaDeConsultas resilienciaDeConsultas(
            @Value("${aportaya.notificaciones.consultas.tiempo-maximo}") Duration tiempoMaximo,
            @Value("${aportaya.notificaciones.consultas.intentos}") int intentos,
            @Value("${aportaya.notificaciones.consultas.espera-inicial}") Duration esperaInicial,
            @Value("${aportaya.notificaciones.consultas.circuito.ventana}") int ventana,
            @Value("${aportaya.notificaciones.consultas.circuito.umbral-de-fallos}") int umbral,
            @Value("${aportaya.notificaciones.consultas.circuito.espera-abierto}") Duration esperaAbierto) {
        return new ResilienciaDeConsultas(tiempoMaximo, intentos, esperaInicial, ventana, umbral, esperaAbierto);
    }

    @Bean
    @ConditionalOnProperty(name = "aportaya.notificaciones.consultas.habilitado", havingValue = "true")
    CredencialDeServicio credencialDeServicio(
            @Value("${aportaya.servicios.identidad}") URI identidad,
            @Value("${aportaya.notificaciones.consultas.tiempo-maximo}") Duration timeout,
            @Value("${aportaya.notificaciones.consultas.cuenta-servicio.telefono}") String telefono,
            @Value("${aportaya.notificaciones.consultas.cuenta-servicio.clave}") String clave,
            @Value("${aportaya.notificaciones.consultas.cuenta-servicio.factor-totp-semilla}") String semilla) {
        if (telefono.isBlank() || clave.isBlank() || semilla.isBlank()) {
            throw new IllegalStateException("aportaya.notificaciones.consultas.habilitado=true exige la cuenta de"
                    + " servicio completa: NOTIFICACIONES_SERVICIO_TELEFONO, NOTIFICACIONES_SERVICIO_CLAVE y"
                    + " NOTIFICACIONES_SERVICIO_TOTP_SEMILLA");
        }
        return CredencialDeServicioConfigurada.de(
                "notificaciones", "NOTIFICACIONES", identidad, timeout, "", telefono, clave, semilla);
    }

    @Bean
    @ConditionalOnProperty(
            name = "aportaya.notificaciones.consultas.habilitado",
            havingValue = "false",
            matchIfMissing = true)
    CredencialDeServicio sinCredencialDeServicio() {
        return CredencialDeServicio.ninguna();
    }

    @Bean
    GruposParaAvisos gruposParaAvisos(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.grupos}") String url,
            CredencialDeServicio credencial,
            ResilienciaDeConsultas resiliencia) {
        return new GruposParaAvisosPorHttp(new ClienteDelDueno(constructor, url, "grupos", credencial, resiliencia));
    }

    @Bean
    AportesParaAvisos aportesParaAvisos(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.aportes}") String url,
            CredencialDeServicio credencial,
            ResilienciaDeConsultas resiliencia) {
        return new AportesParaAvisosPorHttp(new ClienteDelDueno(constructor, url, "aportes", credencial, resiliencia));
    }

    /** Sin credencial (consultas apagadas) contesta «no disponible»: las campanas esperan y no sale nada. */
    @Bean
    PermisosDeAvisosComerciales permisosDeAvisosComerciales(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.identidad}") String url,
            CredencialDeServicio credencial,
            ResilienciaDeConsultas resiliencia) {
        return new PermisosDeAvisosPorHttp(new ClienteDelDueno(constructor, url, "identidad", credencial, resiliencia));
    }

    @Bean
    PermisosVigentes permisosVigentes(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.identidad}") String url,
            CredencialDeServicio credencial,
            ResilienciaDeConsultas resiliencia) {
        return new PermisosVigentesPorHttp(new ClienteDelDueno(constructor, url, "identidad", credencial, resiliencia));
    }

    /** CU-34: a quienes avisar un precio nuevo. Sin credencial contesta «no disponible» y el aviso no sale. */
    @Bean
    PersonasALasQueLesRige personasALasQueLesRige(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.nucleo-financiero}") String url,
            CredencialDeServicio credencial,
            ResilienciaDeConsultas resiliencia) {
        return new PersonasALasQueLesRigePorHttp(
                new ClienteDelDueno(constructor, url, "nucleo-financiero", credencial, resiliencia));
    }

    /** CU-52 y CU-53: de quien es el reclamo que se resolvio. */
    @Bean
    DeQuienEsElReclamo deQuienEsElReclamo(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.cumplimiento}") String url,
            CredencialDeServicio credencial,
            ResilienciaDeConsultas resiliencia) {
        return new DeQuienEsElReclamoPorHttp(
                new ClienteDelDueno(constructor, url, "cumplimiento", credencial, resiliencia));
    }
}
