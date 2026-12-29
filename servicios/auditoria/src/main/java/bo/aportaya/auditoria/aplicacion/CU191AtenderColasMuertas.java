package bo.aportaya.auditoria.aplicacion;

import bo.aportaya.auditoria.infraestructura.BitacoraRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.LectorDeColasMuertas;
import bo.aportaya.plataforma.mensajeria.LectorDeColasMuertas.MensajeMuerto;
import bo.aportaya.plataforma.mensajeria.LectorDeColasMuertas.Situacion;
import bo.aportaya.plataforma.mensajeria.ReprocesoDeColaMuerta;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-191 · La bandeja de mensajes que ningun consumidor pudo procesar, y su reproceso.
 *
 * <p>El pedido queda en la bitacora ANTES de republicar y el resultado despues: si el proceso se cae en el medio, queda
 * quien lo pidio y por que. Pedirlo dos veces no duplica: la segunda corrida no encuentra nada despues de lo confirmado,
 * y ademas todo consumidor de la casa descarta un {@code event_id} repetido.
 */
@Service
public class CU191AtenderColasMuertas {

    static final CodigoError NADA_QUE_REPROCESAR = CodigoError.de(191, 1);
    static final CodigoError COLA_NO_DISPONIBLE = CodigoError.de(191, 2);

    private static final Pattern TOPICO = Pattern.compile("aportaya\\.[a-z_]+\\.[a-z_]+");
    private static final Duration PLAZO = Duration.ofSeconds(20);

    public record Bandeja(
            boolean disponible, List<MensajeMuerto> mensajes, boolean recortada, int ultimosPorParticion) {}

    public record Reprocesado(int republicados, int estacionados) {}

    private final ObjectProvider<LectorDeColasMuertas> lector;
    private final ObjectProvider<ReprocesoDeColaMuerta> reproceso;
    private final Datos datos;
    private final BitacoraRepositorio bitacora;
    private final TransactionTemplate transaccion;
    private final Reloj reloj;
    private final Map<String, Object> turnos = new ConcurrentHashMap<>();

    public CU191AtenderColasMuertas(
            ObjectProvider<LectorDeColasMuertas> lector,
            ObjectProvider<ReprocesoDeColaMuerta> reproceso,
            Datos datos,
            BitacoraRepositorio bitacora,
            TransactionTemplate transaccion,
            Reloj reloj) {
        this.lector = lector;
        this.reproceso = reproceso;
        this.datos = datos;
        this.bitacora = bitacora;
        this.transaccion = transaccion;
        this.reloj = reloj;
    }

    /** Si el broker no responde se dice: una lista vacia se leeria como «no hay nada pendiente». */
    public Bandeja listar() {
        var disponible = Optional.ofNullable(lector.getIfAvailable());
        if (disponible.isEmpty()) {
            return new Bandeja(false, List.of(), false, 0);
        }
        try {
            var leida = disponible.get().bandeja();
            return new Bandeja(true, leida.mensajes(), leida.recortada(), leida.ultimosPorParticion());
        } catch (org.apache.kafka.common.KafkaException sinBroker) {
            return new Bandeja(false, List.of(), false, 0);
        }
    }

    public Reprocesado reprocesar(String topico, String motivo, ContextoSesion ctx) {
        var quienLee = lector.getIfAvailable();
        var quienReprocesa = reproceso.getIfAvailable();
        if (quienLee == null || quienReprocesa == null) {
            throw new ColaNoDisponible();
        }
        if (!TOPICO.matcher(topico).matches()) {
            throw new NadaQueReprocesar();
        }
        synchronized (turnos.computeIfAbsent(topico, t -> new Object())) {
            if (quienLee.de(topico).stream().noneMatch(m -> m.situacion() == Situacion.PENDIENTE)) {
                throw new NadaQueReprocesar();
            }
            anotar(topico, "{\"pedido\":true}", motivo, ctx);
            ReprocesoDeColaMuerta.Resultado r;
            try {
                r = quienReprocesa.reprocesar(topico, PLAZO);
            } catch (InterruptedException interrumpido) {
                Thread.currentThread().interrupt();
                throw new ColaNoDisponible();
            } catch (Exception fallo) {
                throw new ColaNoDisponible();
            }
            anotar(
                    topico,
                    "{\"republicados\":" + r.republicados() + ",\"estacionados\":" + r.estacionados() + "}",
                    motivo,
                    ctx);
            return new Reprocesado(r.republicados(), r.estacionados());
        }
    }

    private void anotar(String topico, String valor, String motivo, ContextoSesion ctx) {
        var cola = UUID.nameUUIDFromBytes(topico.getBytes(StandardCharsets.UTF_8));
        transaccion.executeWithoutResult(t -> datos.conContexto(ctx, dsl -> {
            bitacora.registrarCambioDeCatalogo(
                    dsl,
                    "cola_muerta",
                    cola,
                    "ACTUALIZACION",
                    ctx.usuarioId(),
                    ctx.rol(),
                    UUID.nameUUIDFromBytes(ctx.traza().id().getBytes(StandardCharsets.UTF_8)),
                    "{\"topico\":\"" + topico + "\"}",
                    valor,
                    motivo,
                    OffsetDateTime.ofInstant(reloj.ahora(), ZoneOffset.UTC));
            return null;
        }));
    }

    static final class NadaQueReprocesar extends ErrorDeNegocio {
        private static final long serialVersionUID = 1L;

        NadaQueReprocesar() {
            super(NADA_QUE_REPROCESAR, "No queda nada pendiente en esa cola. Actualizá la lista.");
        }

        @Override
        public int estadoHttp() {
            return 409;
        }
    }

    static final class ColaNoDisponible extends ErrorDeNegocio {
        private static final long serialVersionUID = 1L;

        ColaNoDisponible() {
            super(COLA_NO_DISPONIBLE, "La cola de mensajes no responde. Probá de nuevo en unos minutos.");
        }

        @Override
        public int estadoHttp() {
            return 503;
        }
    }
}
