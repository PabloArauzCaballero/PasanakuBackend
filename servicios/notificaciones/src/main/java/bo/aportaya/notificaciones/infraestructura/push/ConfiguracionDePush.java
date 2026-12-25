package bo.aportaya.notificaciones.infraestructura.push;

import bo.aportaya.notificaciones.aplicacion.CU83DespacharLote.AdaptadorMensajeria;
import bo.aportaya.notificaciones.dominio.puertos.ProveedorDePush;
import bo.aportaya.notificaciones.infraestructura.correo.EnrutadorDeCorreo;
import bo.aportaya.plataforma.datos.Datos;
import java.time.Clock;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.core.env.Environment;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * Que proveedor push queda conectado (Ola 3, L2). Con {@code aportaya.notificaciones.push.habilitado=false} (el valor
 * versionado, A4 sin decidir) sale el SIMULADO: nada sale a la red. Encendido, {@code proveedor} elige {@code fcm} o
 * {@code apns} y sus credenciales son OBLIGATORIAS y llegan SOLO por entorno, sin valor por omision: si falta una, el
 * servicio NO arranca (regla 90.3.4). Variables (enlace relajado de Spring):
 * <ul>
 *   <li>FCM: {@code APORTAYA_NOTIFICACIONES_PUSH_FCM_PROYECTO}, {@code _FCM_CUENTA}, {@code _FCM_CLAVEPRIVADA}
 *   <li>APNs: {@code APORTAYA_NOTIFICACIONES_PUSH_APNS_EQUIPO}, {@code _APNS_CLAVEID}, {@code _APNS_TEMA},
 *       {@code _APNS_CLAVEPRIVADA}
 * </ul>
 */
@Configuration
public class ConfiguracionDePush {

    @Bean
    public ProveedorDePush proveedorDePush(
            Environment entorno,
            @Value("${aportaya.notificaciones.push.habilitado:false}") boolean habilitado,
            @Value("${aportaya.notificaciones.push.proveedor:simulado}") String proveedor,
            @Value("${aportaya.notificaciones.push.tiempo-maximo:PT5S}") Duration tiempoMaximo) {
        if (!habilitado) {
            return new ProveedorDePushSimulado();
        }
        return switch (proveedor) {
            case "fcm" ->
                new ProveedorDePushFcm(
                        entorno.getProperty("aportaya.notificaciones.push.fcm.url", "https://fcm.googleapis.com"),
                        entorno.getProperty(
                                "aportaya.notificaciones.push.fcm.url-oauth", "https://oauth2.googleapis.com/token"),
                        entorno.getRequiredProperty("aportaya.notificaciones.push.fcm.proyecto"),
                        entorno.getRequiredProperty("aportaya.notificaciones.push.fcm.cuenta"),
                        entorno.getRequiredProperty("aportaya.notificaciones.push.fcm.clave-privada"),
                        tiempoMaximo,
                        Clock.systemUTC());
            case "apns" ->
                new ProveedorDePushApns(
                        entorno.getProperty("aportaya.notificaciones.push.apns.url", "https://api.push.apple.com"),
                        entorno.getRequiredProperty("aportaya.notificaciones.push.apns.equipo"),
                        entorno.getRequiredProperty("aportaya.notificaciones.push.apns.clave-id"),
                        entorno.getRequiredProperty("aportaya.notificaciones.push.apns.tema"),
                        entorno.getRequiredProperty("aportaya.notificaciones.push.apns.clave-privada"),
                        tiempoMaximo,
                        Clock.systemUTC());
            default ->
                throw new IllegalStateException(
                        "aportaya.notificaciones.push.proveedor debe ser fcm o apns con el push habilitado");
        };
    }

    @Bean
    public CanalesDePush canalesDePush(Datos datos, PlatformTransactionManager transacciones) {
        return new CanalesDePush(datos, transacciones);
    }

    @Bean
    public HechoDelEnvio hechoDelEnvio(Datos datos, PlatformTransactionManager transacciones) {
        return new HechoDelEnvio(datos, transacciones);
    }

    /**
     * El adaptador que usa CU-83: PUSH por el proveedor push; el resto, por el enrutador de correo (L4), que manda el
     * CORREO de {@code CORREO_GMAIL_API} por Gmail y lo demas por el simulador de siempre.
     */
    @Bean
    @Primary
    public AdaptadorMensajeria enrutadorDePush(
            EnrutadorDeCorreo otrosCanales,
            ProveedorDePush proveedor,
            CanalesDePush canales,
            HechoDelEnvio hechos,
            @Value("${aportaya.notificaciones.push.titulo}") String titulo,
            @Value("${aportaya.notificaciones.push.cuerpo}") String cuerpo) {
        return new EnrutadorDePush(otrosCanales, proveedor, canales, hechos, titulo, cuerpo);
    }
}
