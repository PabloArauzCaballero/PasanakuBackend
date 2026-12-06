package bo.aportaya.conversaciones.tiempo_real;

import bo.aportaya.conversaciones.aplicacion.tiempo_real.AutorizacionEnVivo;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.CU153AutenticarSocket;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.CU153EmitirBoleto;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.CU153ListarEventos;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.EnvioPorSocket;
import bo.aportaya.conversaciones.infraestructura.tiempo_real.BoletoRepositorio;
import bo.aportaya.conversaciones.infraestructura.tiempo_real.FeedRepositorio;
import bo.aportaya.conversaciones.web.tiempo_real.ConfiguracionDelSocket;
import bo.aportaya.conversaciones.web.tiempo_real.ManejadorDelChat;
import bo.aportaya.conversaciones.web.tiempo_real.SocketsEnVivo;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import bo.aportaya.plataforma.web.seguridad.ListaDeRevocaciones;
import java.util.HashMap;
import java.util.Map;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.context.PropertyPlaceholderAutoConfiguration;
import org.springframework.boot.autoconfigure.web.servlet.DispatcherServletAutoConfiguration;
import org.springframework.boot.autoconfigure.web.servlet.ServletWebServerFactoryAutoConfiguration;
import org.springframework.boot.autoconfigure.websocket.servlet.WebSocketServletAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Una replica del canal en vivo levantada de verdad (Tomcat en puerto aleatorio, PostgreSQL real) con las piezas de
 * L2 y los puertos de L1 como DOBLES DECLARADOS ({@link DoblesDeL1}). No es el contexto entero de conversaciones: el
 * arranque completo lo cubre {@code ArranqueTest}; aca se prueba el socket con un cliente WebSocket real.
 */
final class ServidorDeSocket implements AutoCloseable {

    private final ConfigurableApplicationContext contexto;

    private ServidorDeSocket(ConfigurableApplicationContext contexto) {
        this.contexto = contexto;
    }

    static ServidorDeSocket levantar(Map<String, Object> propiedades, Class<?>... extras) {
        Map<String, Object> todas = new HashMap<>();
        todas.put("server.port", 0);
        todas.put("spring.main.banner-mode", "off");
        todas.put("aportaya.conversaciones.tiempo-real.autenticar-en", "PT1S");
        todas.putAll(propiedades);
        Class<?>[] fuentes = new Class<?>[extras.length + 1];
        fuentes[0] = Replica.class;
        System.arraycopy(extras, 0, fuentes, 1, extras.length);
        // Como argumentos de linea de comando: ganan sobre application.yml (las default properties no).
        String[] argumentos = todas.entrySet().stream()
                .map(e -> "--" + e.getKey() + "=" + e.getValue())
                .toArray(String[]::new);
        var contexto = new SpringApplicationBuilder(fuentes)
                .web(WebApplicationType.SERVLET)
                .run(argumentos);
        return new ServidorDeSocket(contexto);
    }

    int puerto() {
        return ((ServletWebServerApplicationContext) contexto).getWebServer().getPort();
    }

    <T> T bean(Class<T> tipo) {
        return contexto.getBean(tipo);
    }

    @Override
    public void close() {
        contexto.close();
    }

    @TestConfiguration(proxyBeanMethods = false)
    @EnableTransactionManagement(proxyTargetClass = true)
    @ImportAutoConfiguration({
        PropertyPlaceholderAutoConfiguration.class,
        ServletWebServerFactoryAutoConfiguration.class,
        DispatcherServletAutoConfiguration.class,
        WebSocketServletAutoConfiguration.class
    })
    @Import({
        CU153EmitirBoleto.class,
        CU153AutenticarSocket.class,
        CU153ListarEventos.class,
        bo.aportaya.conversaciones.aplicacion.tiempo_real.CU153MarcarLectura.class,
        bo.aportaya.conversaciones.infraestructura.tiempo_real.LecturaRepositorio.class,
        AutorizacionEnVivo.class,
        EnvioPorSocket.class,
        SocketsEnVivo.class,
        ManejadorDelChat.class,
        bo.aportaya.conversaciones.web.tiempo_real.LatidosDelSocket.class,
        ConfiguracionDelSocket.class,
        BoletoRepositorio.class,
        FeedRepositorio.class
    })
    static class Replica {

        @Bean
        DataSource fuente() {
            var c = BaseDePrueba.contenedor();
            return new DriverManagerDataSource(c.getJdbcUrl(), c.getUsername(), c.getPassword());
        }

        @Bean
        PlatformTransactionManager transacciones(DataSource fuente) {
            return new DataSourceTransactionManager(fuente);
        }

        @Bean
        DSLContext dsl(DataSource fuente) {
            return DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        }

        @Bean
        Datos datos(DSLContext dsl) {
            return new Datos(dsl);
        }

        @Bean
        Reloj reloj() {
            return Reloj.delSistema();
        }

        @Bean
        ListaDeRevocaciones revocaciones() {
            return new ListaDeRevocaciones();
        }

        @Bean
        DoblesDeL1.Acceso acceso(DSLContext dsl) {
            return new DoblesDeL1.Acceso(dsl);
        }

        @Bean
        DoblesDeL1.Miembros miembros(DSLContext dsl) {
            return new DoblesDeL1.Miembros(dsl);
        }

        @Bean
        DoblesDeL1.Envio envio(DSLContext dsl, PlatformTransactionManager transacciones) {
            return new DoblesDeL1.Envio(dsl, new TransactionTemplate(transacciones));
        }
    }
}
