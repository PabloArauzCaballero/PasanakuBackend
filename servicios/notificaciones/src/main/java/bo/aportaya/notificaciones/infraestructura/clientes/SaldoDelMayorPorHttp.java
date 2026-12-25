package bo.aportaya.notificaciones.infraestructura.clientes;

import static bo.aportaya.notificaciones.infraestructura.clientes.LecturaDelPacto.requerido;

import bo.aportaya.notificaciones.dominio.puertos.RespuestaFueraDeContrato;
import bo.aportaya.notificaciones.dominio.puertos.SaldoDelMayor;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.Optional;
import java.util.UUID;

/**
 * D-16 · {@code GET /billetera/usuarios/{usuarioId}/saldo-disponible?moneda=} (pacto
 * {@code contratos/pactos/nucleo-financiero-notificaciones-saldo-consulta.json}). ENDPOINT FALTANTE en
 * nucleo-financiero (hoy el saldo es por {@code cuentaId} y para su titular): verificado contra un doble
 * ({@code SaldoDelMayorPorHttpTest}). El saldo sale del mayor (regla 91.1.5); acá no se calcula.
 */
public final class SaldoDelMayorPorHttp implements SaldoDelMayor {

    static final String RUTA = "/billetera/usuarios/{usuarioId}/saldo-disponible?moneda={moneda}";
    private static final String DESTINO = "nucleo-financiero";

    private final ClienteDelDueno mayor;

    public SaldoDelMayorPorHttp(ClienteDelDueno mayor) {
        this.mayor = mayor;
    }

    @Override
    public Optional<Saldo> disponible(UUID usuarioId, String moneda, UUID correlacion) {
        return mayor.consultar(RUTA, Respuesta.class, correlacion, usuarioId, moneda)
                .map(r -> r.aSaldo(usuarioId, moneda));
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Respuesta(UUID usuarioId, LecturaDelPacto.Importe disponible) {

        Saldo aSaldo(UUID pedido, String moneda) {
            if (!pedido.equals(requerido(usuarioId, DESTINO, "usuarioId"))) {
                throw new RespuestaFueraDeContrato(DESTINO, "contesto el saldo de otra persona");
            }
            var importe = LecturaDelPacto.importe(disponible, DESTINO, "disponible");
            if (!importe.moneda().equals(moneda)) {
                throw new RespuestaFueraDeContrato(DESTINO, "contesto otra moneda");
            }
            return new Saldo(importe.monto(), importe.moneda());
        }
    }
}
