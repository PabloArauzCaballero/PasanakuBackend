package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.puertos.ProveedorDeRecargas.CobroQr;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.OrdenRecargaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-10 · La orden de recarga por id, para que la app la siga sin crear otra (H4.S1.M2).
 *
 * <p>Solo el titular de la billetera de la orden la ve: el chequeo a nivel de objeto (90.1.3) es explicito aunque la
 * politica de fila ya la esconda, y para cualquier otra persona la respuesta es la misma que para una orden que no
 * existe: no se distingue «no es tuya» de «no existe», para no confirmar que un identificador ajeno es real.
 */
@Service
public class ConsultarRecarga {

    private final Datos datos;
    private final OrdenRecargaRepositorio ordenes;
    private final CuentaBilleteraRepositorio cuentas;

    public ConsultarRecarga(Datos datos, OrdenRecargaRepositorio ordenes, CuentaBilleteraRepositorio cuentas) {
        this.datos = datos;
        this.ordenes = ordenes;
        this.cuentas = cuentas;
    }

    /** La orden con su QR; el QR solo mientras la orden sigue {@code PENDIENTE} (despues ya no hay nada que pagar). */
    public record Vista(
            UUID ordenRecargaId, String estado, OffsetDateTime expiraEn, Dinero acreditara, Optional<CobroQr> qr) {}

    @Transactional(readOnly = true)
    public Vista ver(UUID ordenId, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            var orden = ordenes.ver(dsl, ordenId).orElseThrow(() -> new RecargaNoEncontrada(ordenId));
            var cuenta = cuentas.ver(dsl, orden.cuentaId()).orElseThrow(() -> new RecargaNoEncontrada(ordenId));
            if (!ctx.usuarioId().equals(cuenta.usuarioId())) {
                throw new RecargaNoEncontrada(ordenId);
            }
            Optional<CobroQr> qr =
                    "PENDIENTE".equals(orden.estado()) ? ordenes.cobroQr(dsl, ordenId) : Optional.empty();
            return new Vista(orden.id(), orden.estado(), orden.expiraEn(), orden.acreditado(), qr);
        });
    }

    /** AP-CU10-09 · 404. Tambien cuando la orden es de otra persona. */
    public static class RecargaNoEncontrada extends ErrorDeNegocio {
        private static final long serialVersionUID = 1L;

        public RecargaNoEncontrada(UUID ordenId) {
            super(CodigoError.de(10, 9), "Esa orden de recarga no existe.");
        }
    }
}
