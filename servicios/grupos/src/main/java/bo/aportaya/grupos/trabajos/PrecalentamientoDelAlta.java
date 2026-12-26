package bo.aportaya.grupos.trabajos;

import bo.aportaya.grupos.aplicacion.CU20CrearGrupo;
import bo.aportaya.grupos.dominio.puertos.HechosDeOtrosServicios;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Recorre una vez, al arrancar, el camino de lectura de crear un grupo (CU-20), para que no lo pague la primera persona.
 *
 * <p>El 2026-12-25 en TEST la primera alta tras un despliegue tardo 16,8 s —la sesion de servicio y cinco consultas en
 * frio, una detras de otra— y el gateway corto a los 15 s con un 504 aunque el grupo quedo creado; la segunda, 3,3 s.
 *
 * <p>Solo LEE y no pide permisos nuevos: a tarifas y a cumplimiento les pregunta sin sesion y un 401 alcanza para abrir
 * la conexion. Los demas servicios pueden arrancar despues que este, asi que insiste hasta que transparencia conteste
 * con la credencial de servicio, o hasta agotar los intentos. Que falle no afecta la salud del servicio.
 */
@Component
@ConditionalOnProperty(name = "aportaya.grupos.precalentamiento.habilitado", havingValue = "true")
public class PrecalentamientoDelAlta {

    private static final Logger LOG = LoggerFactory.getLogger(PrecalentamientoDelAlta.class);

    /** Nadie: ninguna persona ni alta lleva este identificador. */
    private static final UUID NADIE =
            UUID.nameUUIDFromBytes("grupos.precalentamiento".getBytes(StandardCharsets.UTF_8));

    private final HechosDeOtrosServicios afuera;
    private final CU20CrearGrupo alta;
    private final String codigoTarifario;
    private final String servicioDeLicencia;
    private final int intentos;
    private final Duration espera;

    public PrecalentamientoDelAlta(
            HechosDeOtrosServicios afuera,
            CU20CrearGrupo alta,
            @Value("${aportaya.tarifas.codigo-tarifario}") String codigoTarifario,
            @Value("${aportaya.grupo.servicio-de-licencia}") String servicioDeLicencia,
            @Value("${aportaya.grupos.precalentamiento.intentos}") int intentos,
            @Value("${aportaya.grupos.precalentamiento.espera}") Duration espera) {
        this.afuera = afuera;
        this.alta = alta;
        this.codigoTarifario = codigoTarifario;
        this.servicioDeLicencia = servicioDeLicencia;
        this.intentos = intentos;
        this.espera = espera;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void alArrancar() {
        Thread.ofPlatform().daemon().name("precalentamiento-del-alta").start(this::insistir);
    }

    /** Devuelve si transparencia llego a contestar con la credencial de servicio. */
    boolean insistir() {
        for (int intento = 1; intento <= intentos; intento++) {
            if (recorrer()) {
                LOG.info("precalentamiento del alta listo en el intento {}", intento);
                return true;
            }
            if (intento < intentos && !esperar()) return false;
        }
        LOG.warn("precalentamiento del alta sin completar tras {} intentos: la primera alta puede tardar", intentos);
        return false;
    }

    private boolean recorrer() {
        Traza traza = new Traza(UUID.randomUUID().toString());
        paso("base", () -> alta.yaCreado(NADIE, ContextoSesion.deSistema(NADIE, traza)));
        paso("tarifas", () -> afuera.tarifarioVigente(codigoTarifario));
        paso("cumplimiento", () -> afuera.licenciaHabilita(servicioDeLicencia));
        paso("identidad", () -> afuera.nivelDeKyc(NADIE));
        // La primera invitacion pregunta esto. En frio pasaba del plazo, se tomaba por «no quiere mensajes» y la
        // invitacion
        // no se creaba aunque la respuesta fuera 201 (TEST, 2026-12-25).
        paso("notificaciones", () -> afuera.contactoSuprimido(NADIE.toString(), "INVITACION_GRUPO", NADIE));
        try {
            return afuera.etapasDe(List.of(NADIE)).isPresent();
        } catch (RuntimeException fallo) {
            registrar("transparencia", fallo);
            return false;
        }
    }

    private void paso(String cual, Runnable lectura) {
        try {
            lectura.run();
        } catch (RuntimeException fallo) {
            registrar(cual, fallo);
        }
    }

    /** Solo el paso y la clase del fallo: nada de lo que viaja en la llamada (regla 90.2.1). */
    private static void registrar(String cual, RuntimeException fallo) {
        LOG.info(
                "precalentamiento del alta, {} todavia no: {}",
                cual,
                fallo.getClass().getSimpleName());
    }

    private boolean esperar() {
        try {
            Thread.sleep(espera);
            return true;
        } catch (InterruptedException corte) {
            Thread.currentThread().interrupt();
            return false;
        }
    }
}
