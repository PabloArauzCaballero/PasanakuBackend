package bo.aportaya.notificaciones.trabajos;

import bo.aportaya.notificaciones.aplicacion.MedicionDeProveedores;
import bo.aportaya.notificaciones.infraestructura.CambioDeProveedorRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * E6 · Cada minuto: cuántos envíos hay en la cola muerta sin reprocesar ({@code aportaya.notificaciones.cola_muerta}) y las
 * series de cada proveedor en cero. Solo lee, así que corre en todas las réplicas; el tablero toma el máximo.
 */
@Component
public class MedicionPeriodicaDeMensajeria {

    private static final Logger LOG = LoggerFactory.getLogger(MedicionPeriodicaDeMensajeria.class);

    private final Datos datos;
    private final CambioDeProveedorRepositorio repo;
    private final MedicionDeProveedores medicion;
    private final MeterRegistry metricas;
    /** Vacio hasta la primera medicion: publicar un 0 al arrancar diria «no hay ninguno» sin haber mirado. */
    private volatile AtomicInteger colaMuerta;

    public MedicionPeriodicaDeMensajeria(
            Datos datos, CambioDeProveedorRepositorio repo, MedicionDeProveedores medicion, MeterRegistry metricas) {
        this.datos = datos;
        this.repo = repo;
        this.medicion = medicion;
        this.metricas = metricas;
    }

    @Scheduled(fixedDelayString = "${aportaya.mensajeria.medicion.intervalo:PT1M}")
    @Transactional(readOnly = true)
    public void medir() {
        ContextoSesion sistema = ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
        try {
            datos.conContexto(sistema, dsl -> {
                publicar(repo.enColaMuerta(dsl));
                repo.proveedores(dsl).forEach(p -> medicion.preparar(p.codigo(), p.canales()));
                return null;
            });
        } catch (RuntimeException sinBase) {
            LOG.warn("No se pudo medir la mensajeria en esta vuelta", sinBase);
        }
    }

    private void publicar(int cuantos) {
        if (colaMuerta == null) {
            colaMuerta = metricas.gauge("aportaya.notificaciones.cola_muerta", new AtomicInteger(cuantos));
        } else {
            colaMuerta.set(cuantos);
        }
    }
}
