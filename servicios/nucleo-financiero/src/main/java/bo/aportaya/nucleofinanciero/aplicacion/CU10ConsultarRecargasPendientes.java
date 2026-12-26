package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.RecargasPorPreguntarRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-10 · la consulta automatica al banco de las recargas pendientes (U2, H3.S2.M1).
 *
 * <p>Cada orden se resuelve en SU PROPIA transaccion: se reclama con {@code FOR UPDATE SKIP LOCKED}
 * ({@link RecargasPorPreguntarRepositorio#reclamarPendiente}), se le pregunta al banco y, si el banco confirma el importe
 * exacto, se acredita con el mismo camino que usa tesoreria ({@link RecargasConProveedor#confirmar}) y el contexto de
 * Sistema. Dos replicas corriendo a la vez nunca toman la misma orden, y si una carrera con tesoreria o con la
 * propia titular las cruzara, el {@code UPDATE} condicionado y {@code uq_tx_idem} dejan un solo movimiento.
 *
 * <p><b>Compromiso declarado:</b> la llamada al banco ocurre con la fila bloqueada (es lo que hace valer el
 * {@code SKIP LOCKED}), asi que una conexion de la base queda tomada mientras el banco contesta. Lo acota el timeout
 * del cliente del banco ({@code aportaya.proveedor.timeout}, 5 s por defecto) y la corrida procesa de a una orden. Lo
 * que el banco cuente (pendiente, importe distinto, rechazo) lo resuelve {@code confirmar}: una discrepancia se
 * registra y nunca se acredita (U3).
 *
 * <p>El espaciado ante un intento sin acreditacion es exponencial (cadencia, 2x, 4x...) con tope; vive en memoria de
 * cada replica: un reinicio solo vuelve a consultar antes, nunca acredita de mas.
 */
@Service
public class CU10ConsultarRecargasPendientes {

    private static final Logger LOG = LoggerFactory.getLogger(CU10ConsultarRecargasPendientes.class);
    private static final Duration TOPE_DE_ESPERA = Duration.ofSeconds(30);
    private static final Duration OLVIDO = Duration.ofHours(1);

    private final TransactionTemplate transaccion;
    private final Datos datos;
    private final RecargasPorPreguntarRepositorio ordenes;
    private final RecargasConProveedor recargas;
    private final Reloj reloj;
    private final Duration cadencia;
    private final Map<UUID, Espera> esperas = new ConcurrentHashMap<>();

    public CU10ConsultarRecargasPendientes(
            PlatformTransactionManager manager,
            Datos datos,
            RecargasPorPreguntarRepositorio ordenes,
            RecargasConProveedor recargas,
            Reloj reloj,
            @Value("${aportaya.recarga.consulta.cadencia-ms:10000}") long cadenciaMs) {
        this.transaccion = new TransactionTemplate(manager);
        this.datos = datos;
        this.ordenes = ordenes;
        this.recargas = recargas;
        this.reloj = reloj;
        this.cadencia = Duration.ofMillis(cadenciaMs);
    }

    /** Lo que paso en una corrida; ningun dato de personas, solo cuentas. */
    public record Corrida(int consultadas, int acreditadas, int sinCambio, int fallidas) {}

    /** @param maximo cuantas ordenes consulta como mucho esta corrida */
    public Corrida consultar(ContextoSesion sistema, int maximo) {
        Set<UUID> vistas = new HashSet<>(esperasVigentes());
        int consultadas = 0;
        int acreditadas = 0;
        int sinCambio = 0;
        int fallidas = 0;
        while (consultadas < maximo) {
            Resultado resultado;
            var enCurso = new java.util.concurrent.atomic.AtomicReference<UUID>();
            try {
                resultado = transaccion.execute(estado -> resolverUna(sistema, vistas, enCurso));
            } catch (RuntimeException fallo) {
                // El banco fallo (5xx) o la transaccion se revirtio: la orden sigue pendiente y se espera antes de
                // volver a preguntar, igual que si no hubiera respondido.
                if (enCurso.get() != null) {
                    esperar(enCurso.get());
                }
                // Una orden que falla no tumba a las demas; la proxima corrida la reintenta. Sin datos en el log.
                LOG.warn(
                        "CU-10 consulta automatica · una orden no se pudo resolver: {}",
                        fallo.getClass().getSimpleName());
                fallidas++;
                consultadas++;
                continue;
            }
            if (resultado == null || resultado.id().isEmpty()) {
                break;
            }
            consultadas++;
            UUID id = resultado.id().get();
            if (resultado.acreditada()) {
                acreditadas++;
                esperas.remove(id);
            } else {
                sinCambio++;
                esperar(id);
            }
        }
        olvidarViejas();
        return new Corrida(consultadas, acreditadas, sinCambio, fallidas);
    }

    private Resultado resolverUna(
            ContextoSesion sistema, Set<UUID> vistas, java.util.concurrent.atomic.AtomicReference<UUID> enCurso) {
        var ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        Optional<UUID> reclamada = datos.conContexto(sistema, dsl -> ordenes.reclamarPendiente(dsl, ahora, vistas));
        if (reclamada.isEmpty()) {
            return new Resultado(Optional.empty(), false);
        }
        UUID id = reclamada.get();
        vistas.add(id);
        enCurso.set(id);
        try {
            recargas.confirmar(id, sistema);
            return new Resultado(Optional.of(id), true);
        } catch (ErrorDeNegocio sinAcreditar) {
            // Sigue pendiente, el banco no contesto, rechazo o discrepancia: lo que correspondia ya quedo escrito.
            return new Resultado(Optional.of(id), false);
        }
    }

    private record Resultado(Optional<UUID> id, boolean acreditada) {}

    private record Espera(int intentos, Instant hasta) {}

    private java.util.List<UUID> esperasVigentes() {
        Instant ahora = reloj.ahora();
        var vigentes = new ArrayList<UUID>();
        esperas.forEach((id, espera) -> {
            if (espera.hasta().isAfter(ahora)) {
                vigentes.add(id);
            }
        });
        return vigentes;
    }

    private void esperar(UUID id) {
        Instant ahora = reloj.ahora();
        esperas.merge(id, new Espera(1, ahora.plus(minimo(cadencia, TOPE_DE_ESPERA))), (anterior, nueva) -> {
            int intentos = anterior.intentos() + 1;
            Duration espera = cadencia.multipliedBy(1L << Math.min(intentos, 10));
            return new Espera(intentos, ahora.plus(minimo(espera, TOPE_DE_ESPERA)));
        });
    }

    private void olvidarViejas() {
        Instant corte = reloj.ahora().minus(OLVIDO);
        esperas.values().removeIf(espera -> espera.hasta().isBefore(corte));
    }

    private static Duration minimo(Duration a, Duration b) {
        return a.compareTo(b) <= 0 ? a : b;
    }
}
