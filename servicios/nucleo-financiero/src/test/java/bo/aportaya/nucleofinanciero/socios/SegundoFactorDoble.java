package bo.aportaya.nucleofinanciero.socios;

import bo.aportaya.nucleofinanciero.dominio.LigaduraDeRetiro;
import bo.aportaya.nucleofinanciero.dominio.puertos.SegundoFactor;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Doble de identidad: vale una sola evidencia, y anota si se la pregunto con una transaccion abierta. */
record SegundoFactorDoble(String valida, AtomicBoolean conTransaccion) implements SegundoFactor {

    @Override
    public boolean verificado(UUID usuario, String evidencia) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            conTransaccion.set(true);
        }
        return valida.equals(evidencia);
    }

    @Override
    public Optional<Evidencia> evidenciaPara(UUID usuario, String evidencia, LigaduraDeRetiro ligadura) {
        return evidenciaDeRetiro(usuario, evidencia, ligadura);
    }
}
