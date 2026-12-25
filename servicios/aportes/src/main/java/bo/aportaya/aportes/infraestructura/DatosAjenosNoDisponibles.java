package bo.aportaya.aportes.infraestructura;

import bo.aportaya.aportes.aplicacion.DatosAjenosDelPagoAutomatico;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Adaptador por omision de {@link DatosAjenosDelPagoAutomatico} mientras {@code nucleo-financiero} y {@code grupos} no
 * publiquen el saldo de la billetera y el estado del periodo para un llamador de sistema: responde vacio y el pago
 * automatico no cobra nada. Reemplazo DECLARADO, no la integracion real (regla 65).
 */
@Component
public class DatosAjenosNoDisponibles implements DatosAjenosDelPagoAutomatico {

    @Override
    public boolean conectado() {
        return false;
    }

    @Override
    public Optional<Dinero> saldoDeBilletera(UUID participanteId, Moneda moneda) {
        return Optional.empty();
    }

    @Override
    public Optional<Boolean> periodoAbierto(UUID periodoId) {
        return Optional.empty();
    }
}
