package bo.aportaya.nucleofinanciero;

import bo.aportaya.nucleofinanciero.dominio.puertos.ProveedorDeRecargas;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** El banco: responde lo que cada orden tenga programado y cuenta cuantas veces se le pregunto. */
final class BancoProgramable implements ProveedorDeRecargas {
    private final Map<UUID, Confirmacion> respuestas = new ConcurrentHashMap<>();
    private final Map<UUID, AtomicInteger> preguntas = new ConcurrentHashMap<>();
    private final Map<UUID, String> fallos = new ConcurrentHashMap<>();
    private final AtomicInteger cobrosSolicitados = new AtomicInteger();
    final CountDownLatch alguienConsulta = new CountDownLatch(1);
    private volatile CountDownLatch liberar;

    void pendiente(UUID orden, String monto) {
        respuestas.put(
                orden, new Confirmacion(orden, UUID.randomUUID(), Dinero.de(monto, Moneda.BOB), "PENDIENTE", null));
    }

    void pagado(UUID orden, String monto) {
        fallos.remove(orden);
        respuestas.put(
                orden,
                new Confirmacion(
                        orden,
                        UUID.nameUUIDFromBytes(orden.toString().getBytes()),
                        Dinero.de(monto, Moneda.BOB),
                        "CONFIRMADO",
                        OffsetDateTime.now(ZoneOffset.UTC)));
    }

    /** El banco cobro en ese instante (para los bordes del plazo). */
    void pagadoEn(UUID orden, String monto, OffsetDateTime cuando) {
        fallos.remove(orden);
        respuestas.put(
                orden,
                new Confirmacion(
                        orden,
                        UUID.nameUUIDFromBytes(orden.toString().getBytes()),
                        Dinero.de(monto, Moneda.BOB),
                        "CONFIRMADO",
                        cuando));
    }

    void rechazado(UUID orden, String monto) {
        fallos.remove(orden);
        respuestas.put(
                orden, new Confirmacion(orden, UUID.randomUUID(), Dinero.de(monto, Moneda.BOB), "RECHAZADO", null));
    }

    void sinRespuesta(UUID orden) {
        fallos.put(orden, "SIN_RESPUESTA");
    }

    void revienta(UUID orden) {
        fallos.put(orden, "ERROR_BANCO");
    }

    void retener() {
        liberar = new CountDownLatch(1);
    }

    void soltar() {
        if (liberar != null) {
            liberar.countDown();
        }
    }

    /** Cuantas veces se le pidio abrir un cobro: un rechazo ANTES de cobrar no le pide nada al banco. */
    int cobrosSolicitados() {
        return cobrosSolicitados.get();
    }

    int consultas(UUID orden) {
        return preguntas.getOrDefault(orden, new AtomicInteger()).get();
    }

    @Override
    public Optional<CobroQr> solicitar(UUID referencia, Dinero monto) {
        cobrosSolicitados.incrementAndGet();
        return Optional.empty();
    }

    @Override
    public Confirmacion consultar(UUID referencia) {
        preguntas.computeIfAbsent(referencia, r -> new AtomicInteger()).incrementAndGet();
        alguienConsulta.countDown();
        var espera = liberar;
        if (espera != null) {
            try {
                espera.await(20, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        String fallo = fallos.get(referencia);
        if ("SIN_RESPUESTA".equals(fallo)) {
            throw new ErrorDeNegocio(CodigoError.de(10, 5), "El proveedor no confirmo la operacion.");
        }
        if ("ERROR_BANCO".equals(fallo)) {
            throw new IllegalStateException("el banco respondio 500");
        }
        return respuestas.get(referencia);
    }
}
