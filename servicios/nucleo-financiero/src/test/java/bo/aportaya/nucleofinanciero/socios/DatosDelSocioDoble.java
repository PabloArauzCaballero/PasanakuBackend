package bo.aportaya.nucleofinanciero.socios;

import bo.aportaya.nucleofinanciero.socios.dominio.DatosDelSocio;
import bo.aportaya.nucleofinanciero.socios.dominio.QuienOpera;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** El doble de publicidad para la razon social y el NIT (regla 65): responde lo que diga la prueba. */
final class DatosDelSocioDoble implements DatosDelSocio {
    final AtomicReference<Respuesta> respuesta =
            new AtomicReference<>(new Identificado("Comercial Sintetica S.R.L.", "1020304050"));
    final AtomicReference<String> ultimoToken = new AtomicReference<>();
    /** Lo que «lanza» publicidad (500, timeout sin circuito): nula = responde. */
    final AtomicReference<RuntimeException> falla = new AtomicReference<>();
    /** Invariante 6 (ADR-022): cierto si alguna consulta llego con una transaccion de base abierta. */
    final AtomicBoolean llamadaConTransaccion = new AtomicBoolean();

    @Override
    public Respuesta consultar(UUID socioId, QuienOpera quien, String token) {
        ultimoToken.set(token);
        if (falla.get() != null) {
            throw falla.get();
        }
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            llamadaConTransaccion.set(true);
        }
        return respuesta.get();
    }
}
