package bo.aportaya.nucleofinanciero.socios;

import bo.aportaya.nucleofinanciero.socios.dominio.DatosDelSocio;
import bo.aportaya.nucleofinanciero.socios.dominio.QuienOpera;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

/** El doble de publicidad para la razon social y el NIT (regla 65): responde lo que diga la prueba. */
final class DatosDelSocioDoble implements DatosDelSocio {
    final AtomicReference<Respuesta> respuesta =
            new AtomicReference<>(new Identificado("Comercial Sintetica S.R.L.", "1020304050"));
    final AtomicReference<String> ultimoToken = new AtomicReference<>();

    @Override
    public Respuesta consultar(UUID socioId, QuienOpera quien, String token) {
        ultimoToken.set(token);
        return respuesta.get();
    }
}
