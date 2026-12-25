package bo.aportaya.inversiones.aplicacion;

import bo.aportaya.inversiones.dominio.puertos.AliadoDeInversion;
import bo.aportaya.inversiones.dominio.puertos.AliadoDeInversion.AliadoNoDisponible;
import bo.aportaya.inversiones.dominio.puertos.AliadoDeInversion.Estado;
import bo.aportaya.inversiones.infraestructura.ConsultaDeOrdenRepositorio;
import bo.aportaya.inversiones.infraestructura.ConsultaDeOrdenRepositorio.Reclamada;
import bo.aportaya.inversiones.infraestructura.ResolucionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * CU-122 · Vuelve a preguntarle al aliado por las ordenes que quedaron sin respuesta, con la misma referencia, espera
 * creciente y tope. Nunca deja de insistir: una orden se cierra con la respuesta del aliado o con dos personas de Tesoreria.
 *
 * <p>Una orden apartada y todavia no enviada se manda solo si las inversiones estan abiertas. Y por las que Tesoreria
 * libero a mano tambien se pregunta: si el aliado confirma despues, queda como diferencia, sin cobrar ni confirmar nada.
 */
@Service
public class CU122ConsultarOrdenes {

    private static final Logger LOG = LoggerFactory.getLogger(CU122ConsultarOrdenes.class);
    private static final String LIBERADA_A_MANO = "RECHAZADA";

    private final Datos datos;
    private final Transaccionar tx;
    private final ConsultaDeOrdenRepositorio consultas;
    private final ResolucionRepositorio resoluciones;
    private final CU122ConfirmarPosicion confirmacion;
    private final AliadoDeInversion aliado;
    private final Reloj reloj;
    private final Duration base;
    private final Duration tope;
    private final Duration plazoMaximo;
    private final int porVuelta;
    private final List<String> estados;

    public CU122ConsultarOrdenes(
            Datos datos,
            Transaccionar tx,
            ConsultaDeOrdenRepositorio consultas,
            ResolucionRepositorio resoluciones,
            CU122ConfirmarPosicion confirmacion,
            AliadoDeInversion aliado,
            Reloj reloj,
            MeterRegistry metricas,
            @Value("${aportaya.inversiones.ordenes.consulta.base:PT1M}") Duration base,
            @Value("${aportaya.inversiones.ordenes.consulta.tope:PT1H}") Duration tope,
            @Value("${aportaya.inversiones.trabajos.plazo-maximo:PT45S}") Duration plazoMaximo,
            @Value("${aportaya.inversiones.ordenes.consulta.por-vuelta:50}") int porVuelta,
            @Value("${aportaya.inversiones.ordenes.habilitadas:false}") boolean habilitadas) {
        if (base.toSeconds() < 1 || tope.compareTo(base) < 0) {
            throw new IllegalArgumentException(
                    "La espera entre consultas es de un segundo o mas, y el tope no es menor");
        }
        this.datos = datos;
        this.tx = tx;
        this.consultas = consultas;
        this.resoluciones = resoluciones;
        this.confirmacion = confirmacion;
        this.aliado = aliado;
        this.reloj = reloj;
        this.base = base;
        this.tope = tope;
        this.plazoMaximo = plazoMaximo;
        this.porVuelta = porVuelta;
        this.estados = habilitadas ? List.of("ENVIADA", "INCIERTA", "RETENIDA") : List.of("ENVIADA", "INCIERTA");
        Gauge.builder("inversiones.ordenes.sin_respuesta", this, CU122ConsultarOrdenes::contar)
                .description("Ordenes con plata apartada y sin desenlace, y confirmaciones que llegaron tarde")
                .register(metricas);
    }

    /** @return por cuantas se pregunto en esta vuelta. */
    public int consultar(ContextoSesion sistema) {
        long vence = System.nanoTime() + plazoMaximo.toNanos();
        int hechas = 0;
        // De a una: la que no llega a consultarse en esta vuelta no se toma, y su espera no corre en vano.
        while (hechas < porVuelta && System.nanoTime() < vence) {
            List<Reclamada> una = tx.en(
                    () -> datos.conContexto(sistema, dsl -> consultas.reclamar(dsl, estados, base, tope, 1, ahora())));
            if (una.isEmpty()) {
                break;
            }
            preguntar(una.get(0), sistema);
            hechas++;
        }
        return hechas;
    }

    private void preguntar(Reclamada orden, ContextoSesion sistema) {
        try {
            if (LIBERADA_A_MANO.equals(orden.estado())) {
                buscarConfirmacionTardia(orden.id(), sistema);
            } else {
                confirmacion.avanzar(orden.id(), sistema);
            }
        } catch (RuntimeException fallo) {
            // Una orden que no cierra no frena a las demas: queda a la vista de Tesoreria y se vuelve a consultar.
            LOG.warn(
                    "inversiones · la orden {} no se pudo resolver: {}",
                    orden.id(),
                    fallo.getClass().getSimpleName());
        }
    }

    private void buscarConfirmacionTardia(UUID ordenId, ContextoSesion sistema) {
        try {
            aliado.consultar(ordenId)
                    .filter(op -> op.estado() != Estado.PENDIENTE)
                    .ifPresent(op -> tx.en(() -> datos.conContexto(sistema, dsl -> {
                        if (op.estado() == Estado.CONFIRMADO) {
                            resoluciones.anotarTardia(
                                    dsl,
                                    ordenId,
                                    Suscripcion.de(op, reloj.hoy()).json(),
                                    ahora());
                        }
                        consultas.proxima(dsl, ordenId, null);
                        return null;
                    })));
        } catch (AliadoNoDisponible noSeSabe) {
            LOG.debug("inversiones · el aliado no contesto por la orden liberada {}", ordenId);
        }
    }

    private double contar() {
        try {
            var sistema = ContextoSesion.deSistema(
                    new UUID(0, 0), new Traza(UUID.randomUUID().toString()));
            return tx.en(() -> datos.conContexto(sistema, consultas::contarSinRespuesta));
        } catch (RuntimeException sinBase) {
            return -1;
        }
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }
}
