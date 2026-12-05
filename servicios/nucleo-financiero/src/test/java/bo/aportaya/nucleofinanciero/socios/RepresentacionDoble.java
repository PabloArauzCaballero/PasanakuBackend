package bo.aportaya.nucleofinanciero.socios;

import bo.aportaya.nucleofinanciero.socios.dominio.RepresentacionDeSocios;
import bo.aportaya.nucleofinanciero.socios.dominio.RolDelSocio;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/** El doble de {@code publicidad.consultarRepresentacion} (regla 65): responde lo que diga la prueba. */
final class RepresentacionDoble implements RepresentacionDeSocios {
    final AtomicReference<Veredicto> veredicto = new AtomicReference<>(new Representa(RolDelSocio.ADMIN, "ACTIVO"));
    final AtomicInteger consultas = new AtomicInteger();
    final AtomicReference<RuntimeException> falla = new AtomicReference<>();

    @Override
    public Veredicto consultar(UUID socioId, UUID usuarioId) {
        consultas.incrementAndGet();
        if (falla.get() != null) {
            throw falla.get();
        }
        return veredicto.get();
    }
}
