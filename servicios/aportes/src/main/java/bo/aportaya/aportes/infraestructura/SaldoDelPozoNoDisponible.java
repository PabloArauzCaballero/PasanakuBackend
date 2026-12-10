package bo.aportaya.aportes.infraestructura;

import bo.aportaya.aportes.aplicacion.SaldoDelPozoEnElMayor;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Adaptador por omision de {@link SaldoDelPozoEnElMayor} mientras {@code nucleo-financiero} no publique el saldo del
 * pozo: responde vacio, y el cuadre dice {@code SIN_MAYOR} (nunca {@code CUADRA}). Es un reemplazo DECLARADO, no la
 * integracion real (regla 65): se retira cuando exista el endpoint del dueño y su adaptador con circuito.
 */
@Component
public class SaldoDelPozoNoDisponible implements SaldoDelPozoEnElMayor {

    @Override
    public Optional<Dinero> saldoDelPozo(UUID grupoId, Moneda moneda) {
        return Optional.empty();
    }
}
