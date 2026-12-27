package bo.aportaya.plataforma.pruebas;

import bo.aportaya.plataforma.dominio.BancoPagador;
import java.util.UUID;

/** El doble del banco que usan retiros y entregas cumple lo mismo que se le pide a un adaptador real. */
class BancoDeEnsayoTest implements ContratoDelBancoPagador {

    private final BancoDeEnsayo banco = new BancoDeEnsayo(clave -> true);

    @Override
    public BancoPagador banco() {
        return banco;
    }

    @Override
    public void termina(UUID clave, boolean pagada) {
        banco.termina(clave, pagada);
    }

    @Override
    public boolean pierdeLaProximaRespuesta() {
        banco.pierdeLaProxima();
        return true;
    }

    @Override
    public int operaciones() {
        return banco.operaciones();
    }
}
