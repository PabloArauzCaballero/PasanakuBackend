package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.notificaciones.dominio.puertos.ProveedorDePush;
import bo.aportaya.notificaciones.infraestructura.push.ProveedorDePushSimulado;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * El interruptor del push en el ARRANQUE REAL del contexto (regla 90.3.4), no solo leyendo {@code ConfiguracionDePush}:
 * apagado y con las credenciales vacias (lo que entrega el compose por omision) el servicio levanta con el proveedor
 * SIMULADO; encendido sin credenciales NO levanta, y el mensaje del fallo no trae ningun valor. Sin credenciales ni
 * red: no se contacta a FCM/APNs.
 */
class ArranqueConPushTest {

    private static ConfigurableApplicationContext arrancar(String... push) {
        var contenedor = BaseDePrueba.contenedor();
        List<String> propiedades = new ArrayList<>(List.of(
                "spring.datasource.url=" + contenedor.getJdbcUrl(),
                "spring.datasource.username=" + contenedor.getUsername(),
                "spring.datasource.password=" + contenedor.getPassword(),
                "spring.kafka.bootstrap-servers=localhost:9092",
                "aportaya.jwt.jwks-uri=http://identidad:8080/.well-known/jwks.json",
                "SEGURIDAD_PIMIENTA=pimienta-de-prueba",
                "WEBHOOK_SECRETO=secreto-de-prueba-solo-para-pruebas",
                "spring.application.name=notificaciones-arranque-push",
                "server.port=0"));
        propiedades.addAll(List.of(push));
        // Como argumentos de linea de comandos: son lo de MAYOR precedencia y no los pisa el application.yml.
        return new SpringApplicationBuilder(Aplicacion.class)
                .web(WebApplicationType.SERVLET)
                .run(propiedades.stream().map(p -> "--" + p).toArray(String[]::new));
    }

    @Test
    @DisplayName("Apagado y con credenciales vacias el servicio arranca y el proveedor es el simulado")
    void apagadoArrancaConElSimulado() {
        try (var ctx = arrancar(
                "aportaya.notificaciones.push.habilitado=false",
                "aportaya.notificaciones.push.proveedor=simulado",
                "aportaya.notificaciones.push.fcm.proyecto=",
                "aportaya.notificaciones.push.fcm.cuenta=",
                "aportaya.notificaciones.push.fcm.clave-privada=")) {
            assertThat(ctx.getBean(ProveedorDePush.class)).isInstanceOf(ProveedorDePushSimulado.class);
        }
    }

    @Test
    @DisplayName("Encendido con FCM y sin credenciales el servicio NO arranca (no hay valor por omision)")
    void encendidoSinCredencialesNoArranca() {
        assertThatThrownBy(() -> arrancar(
                        "aportaya.notificaciones.push.habilitado=true",
                        "aportaya.notificaciones.push.proveedor=fcm",
                        "aportaya.notificaciones.push.fcm.proyecto=",
                        "aportaya.notificaciones.push.fcm.cuenta=",
                        "aportaya.notificaciones.push.fcm.clave-privada="))
                .isInstanceOf(RuntimeException.class)
                .hasStackTraceContaining("proveedorDePush");
    }

    @Test
    @DisplayName("Encendido con FCM y sin las variables definidas (ausentes, no vacias) el servicio NO arranca")
    void encendidoConCredencialesAusentesNoArranca() {
        assertThatThrownBy(() -> arrancar(
                        "aportaya.notificaciones.push.habilitado=true", "aportaya.notificaciones.push.proveedor=fcm"))
                .isInstanceOf(RuntimeException.class)
                .hasStackTraceContaining("proveedorDePush");
    }

    @Test
    @DisplayName("Encendido con un proveedor desconocido el servicio NO arranca")
    void encendidoConProveedorDesconocidoNoArranca() {
        assertThatThrownBy(() -> arrancar(
                        "aportaya.notificaciones.push.habilitado=true",
                        "aportaya.notificaciones.push.proveedor=simulado"))
                .isInstanceOf(RuntimeException.class)
                .hasStackTraceContaining("proveedorDePush");
    }
}
