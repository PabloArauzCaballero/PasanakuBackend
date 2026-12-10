package bo.aportaya.aportes.aplicacion;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * El implementador de HOY de {@link DeudaConElFondo}: {@code garantia} todavia no publica la deuda con el fondo (H3.S3.M3), asi
 * que no se sabe. Declarado, no un doble de pruebas: es lo que corre en el servicio hasta que exista el adaptador real. Con el
 * dato ausente, un pago tardio va a la cuota y, si sobra, a la billetera de la persona (nada queda sin aplicar).
 */
@Component
class DeudaConElFondoSinGarantia implements DeudaConElFondo {

    @Override
    public Optional<Dinero> de(UUID participanteId, UUID grupoId, Moneda moneda) {
        return Optional.empty();
    }
}
