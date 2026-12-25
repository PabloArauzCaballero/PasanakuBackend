package bo.aportaya.plataforma.pruebas;

import bo.aportaya.plataforma.dominio.BancoPagador;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * DOBLE declarado de un {@link BancoPagador}: una operacion por clave, y anota si la salida ya estaba guardada cuando le llego el
 * pedido.
 */
public final class BancoDeEnsayo implements BancoPagador {
    private final Predicate<UUID> yaEstaGuardada;
    private final Map<UUID, Respuesta> operaciones = new ConcurrentHashMap<>();
    private final List<Boolean> guardadaAlPedir = new ArrayList<>();
    private final List<UUID> pedidas = new ArrayList<>();
    private boolean pierde;

    /** @param yaEstaGuardada mira la base por otra conexion: solo ve lo confirmado. */
    public BancoDeEnsayo(Predicate<UUID> yaEstaGuardada) {
        this.yaEstaGuardada = yaEstaGuardada;
    }

    @Override
    public synchronized void pedir(Salida s) {
        guardadaAlPedir.add(yaEstaGuardada.test(s.clave()));
        pedidas.add(s.clave());
        operaciones.putIfAbsent(
                s.clave(),
                new Respuesta(
                        s.clave(),
                        "B-" + operaciones.size(),
                        s.importe(),
                        Estado.EN_CURSO,
                        Optional.empty(),
                        Optional.empty()));
        if (pierde) {
            pierde = false;
            throw new ErrorDeNegocio(CodigoError.de(10, 5), "sin respuesta");
        }
    }

    @Override
    public synchronized Optional<Respuesta> consultar(UUID clave) {
        return Optional.ofNullable(operaciones.get(clave));
    }

    public synchronized void termina(UUID clave, boolean pagada) {
        var r = operaciones.get(clave);
        operaciones.put(
                clave,
                new Respuesta(
                        clave,
                        r.referenciaDelBanco(),
                        r.importe(),
                        pagada ? Estado.PAGADA : Estado.RECHAZADA,
                        pagada ? Optional.empty() : Optional.of(MotivoDeRechazo.DESTINO_NO_RECIBE),
                        pagada ? Optional.of(OffsetDateTime.now(ZoneOffset.UTC)) : Optional.empty()));
    }

    public synchronized void pierdeLaProxima() {
        pierde = true;
    }

    public synchronized List<Boolean> guardadaAlPedir() {
        return List.copyOf(guardadaAlPedir);
    }

    public synchronized List<UUID> pedidas() {
        return List.copyOf(pedidas);
    }

    public int operaciones() {
        return operaciones.size();
    }
}
