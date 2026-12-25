package bo.aportaya.identidad.trabajos;

import bo.aportaya.identidad.aplicacion.SembrarOperadores;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * CU-197 · Corre la siembra una vez por arranque si el entorno trae la lista ({@code IDENTIDAD_SIEMBRA_OPERADORES} o el
 * archivo de {@code IDENTIDAD_SIEMBRA_ARCHIVO}). Sin lista no hace nada.
 *
 * <p>Solo con perfiles de prueba: en produccion cada alta la hace una persona, con su segundo factor. Y solo si el correo
 * sale de verdad: con el proveedor {@code local} las invitaciones quedarian como enviadas sin haber salido.
 *
 * <p>Va en un hilo aparte porque manda decenas de correos y el servicio no tiene que esperar para declararse listo. Un
 * fallo se avisa y no tumba el servicio.
 */
@Component
public class SiembraDeOperadores {

    private static final Logger BITACORA = LoggerFactory.getLogger(SiembraDeOperadores.class);
    private static final Set<String> DE_PRUEBA = Set.of("local", "test");

    private final SembrarOperadores sembrar;
    private final String lista;
    private final String archivo;
    private final String proveedorDeCorreo;
    private final String[] perfiles;

    public SiembraDeOperadores(
            SembrarOperadores sembrar,
            Environment entorno,
            @Value("${aportaya.identidad.siembra.operadores:}") String lista,
            @Value("${aportaya.identidad.siembra.archivo:}") String archivo,
            @Value("${aportaya.correo.proveedor:local}") String proveedorDeCorreo) {
        this.sembrar = sembrar;
        this.lista = lista;
        this.archivo = archivo;
        this.proveedorDeCorreo = proveedorDeCorreo;
        this.perfiles = entorno.getActiveProfiles();
    }

    @EventListener(ApplicationReadyEvent.class)
    public void alArrancar() {
        if (!lista.isBlank() || !archivo.isBlank()) {
            Thread.ofPlatform().daemon().name("siembra-de-operadores").start(this::correr);
        }
    }

    void correr() {
        boolean soloPrueba = perfiles.length > 0
                && Arrays.stream(perfiles)
                        .map(p -> p.trim().toLowerCase(Locale.ROOT))
                        .allMatch(DE_PRUEBA::contains);
        if (!soloPrueba) {
            BITACORA.warn("siembra de operadores IGNORADA: solo corre con perfil local/test");
            return;
        }
        if ("local".equals(proveedorDeCorreo)) {
            BITACORA.warn("siembra de operadores IGNORADA: NOTIFICATION_EMAIL_PROVIDER=local no manda correos");
            return;
        }
        try {
            String texto = archivo.isBlank() ? lista : Files.readString(Path.of(archivo.strip()));
            BITACORA.info("siembra de operadores: {}", sembrar.ejecutar(texto));
        } catch (IOException ilegible) {
            BITACORA.error("siembra de operadores: no se pudo leer IDENTIDAD_SIEMBRA_ARCHIVO");
        } catch (IllegalArgumentException malEscrita) {
            // El mensaje es de ListaDeSiembra: dice la linea, nunca el correo.
            BITACORA.error("siembra de operadores: no se creo a nadie. {}", malEscrita.getMessage());
        } catch (RuntimeException fallo) {
            // Solo el tipo: el mensaje de la base o del proveedor puede traer un correo.
            BITACORA.error(
                    "siembra de operadores interrumpida ({}); al reiniciar sigue donde quedo",
                    fallo.getClass().getSimpleName());
        }
    }
}
