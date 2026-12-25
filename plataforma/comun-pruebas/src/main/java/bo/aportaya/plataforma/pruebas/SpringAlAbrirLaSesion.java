package bo.aportaya.plataforma.pruebas;

import java.io.OutputStream;
import java.io.PrintStream;
import org.junit.platform.launcher.LauncherSession;
import org.junit.platform.launcher.LauncherSessionListener;
import org.springframework.boot.Banner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.logging.LoggingSystem;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * Paga UNA vez por JVM, al abrir la sesion de JUnit, el primer arranque de Spring y el primero que falla: cargar sus clases.
 * Igual que {@link MockitoAlAbrirLaSesion}, y por el mismo motivo.
 *
 * <p>Sin esto lo pagaba la primera prueba que arranca Spring, dentro de sus 5 s: con el 40 % de un nucleo, {@code
 * InterruptoresEstrictosTest.ajenos()} tardaba 6,6 s y sus hermanas, menos de 1. Lo que cada prueba arranca despues sigue
 * cronometrado, y su limite no cambia.
 */
public final class SpringAlAbrirLaSesion implements LauncherSessionListener {

    /** Sin auto-configuracion: no arranca nada del servicio. */
    static final class Vacia {}

    @Override
    public void launcherSessionOpened(LauncherSession sesion) {
        String registro = System.getProperty(LoggingSystem.SYSTEM_PROPERTY);
        PrintStream salida = System.out;
        // Ni configura el registro, que es de cada prueba, ni deja en la salida un «Application run failed» a
        // proposito.
        System.setProperty(LoggingSystem.SYSTEM_PROPERTY, LoggingSystem.NONE);
        System.setOut(new PrintStream(OutputStream.nullOutputStream()));
        try {
            calentar(false);
            calentar(true);
        } finally {
            System.setOut(salida);
            if (registro == null) {
                System.clearProperty(LoggingSystem.SYSTEM_PROPERTY);
            } else {
                System.setProperty(LoggingSystem.SYSTEM_PROPERTY, registro);
            }
        }
    }

    private static void calentar(boolean queFalle) {
        try {
            arrancar(queFalle).close();
        } catch (RuntimeException noArranco) {
            // El segundo falla a proposito, y un modulo puede tener una guardia que tampoco deje al primero. Las clases
            // ya se
            // cargaron, que es lo unico que se busca aca: lo que este mal de verdad lo dice la prueba que lo mira.
            return;
        }
    }

    static ConfigurableApplicationContext arrancar(boolean queFalle) {
        var aplicacion = new SpringApplication(Vacia.class);
        aplicacion.setWebApplicationType(WebApplicationType.NONE);
        aplicacion.setBannerMode(Banner.Mode.OFF);
        aplicacion.setLogStartupInfo(false);
        aplicacion.setRegisterShutdownHook(false);
        if (queFalle) {
            aplicacion.addInitializers(contexto -> {
                throw new IllegalStateException("a proposito");
            });
        }
        // Un archivo propio y casi vacio: el application.yml del servicio pide variables que una prueba suelta no
        // tiene.
        return aplicacion.run("--spring.config.location=classpath:/pruebas/primer-arranque.yml");
    }
}
