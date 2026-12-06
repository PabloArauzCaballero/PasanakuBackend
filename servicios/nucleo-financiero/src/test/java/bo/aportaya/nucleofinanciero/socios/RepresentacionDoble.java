package bo.aportaya.nucleofinanciero.socios;

import bo.aportaya.nucleofinanciero.socios.dominio.RepresentacionDeSocios;
import bo.aportaya.nucleofinanciero.socios.dominio.RolDelSocio;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** El doble de {@code publicidad.consultarRepresentacion} (regla 65): responde lo que diga la prueba. */
final class RepresentacionDoble implements RepresentacionDeSocios {
    final AtomicReference<Veredicto> veredicto = new AtomicReference<>(new Representa(RolDelSocio.ADMIN, "ACTIVO"));
    final AtomicInteger consultas = new AtomicInteger();
    final AtomicReference<RuntimeException> falla = new AtomicReference<>();
    /** Invariante 6 (ADR-022): cierto si alguna consulta llego con una transaccion de base abierta. */
    final AtomicBoolean llamadaConTransaccion = new AtomicBoolean();

    @Override
    public Veredicto consultar(UUID socioId, UUID usuarioId) {
        consultas.incrementAndGet();
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            llamadaConTransaccion.set(true);
        }
        if (falla.get() != null) {
            throw falla.get();
        }
        return veredicto.get();
    }
}
