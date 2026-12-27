package bo.aportaya.plataforma.pruebas;

import bo.aportaya.plataforma.dominio.BancoPagador.Respuesta;
import bo.aportaya.plataforma.dominio.BancoPagador.Salida;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** El contrato de quien paga se puede cumplir: aca, el pagador mas chico que hace todo bien, con un mapa por base. */
class QuienPagaPorBancoTest implements ContratoDeQuienPagaPorBanco {

    private static final Escrito LISTA = new Escrito(false, false, false, 0);
    private static final Escrito EN_CAMINO = new Escrito(true, false, false, 0);

    private final Map<UUID, Escrito> base = new HashMap<>();
    private final BancoDeEnsayo banco =
            new BancoDeEnsayo(clave -> base.get(clave).enCamino());

    @Override
    public UUID unPedido() {
        UUID clave = UUID.randomUUID();
        base.put(clave, LISTA);
        return clave;
    }

    @Override
    public void mandar(UUID clave) {
        if (LISTA.equals(base.get(clave))) {
            base.put(clave, EN_CAMINO);
        }
        if (banco.consultar(clave).isEmpty()) {
            try {
                banco.pedir(new Salida(clave, Dinero.de("10.00", Moneda.BOB), UUID.randomUUID()));
            } catch (ErrorDeNegocio sinRespuesta) {
                return;
            }
        }
        avisan(clave);
    }

    @Override
    public void avisan(UUID clave) {
        Optional<Respuesta> respuesta = banco.consultar(clave);
        if (respuesta.isEmpty() || !EN_CAMINO.equals(base.get(clave))) {
            return;
        }
        switch (respuesta.get().estado()) {
            case PAGADA -> base.put(clave, new Escrito(false, true, false, 1));
            case RECHAZADA -> base.put(clave, new Escrito(false, false, true, 0));
            case EN_CURSO -> {
                // Sigue en camino.
            }
        }
    }

    @Override
    public Escrito escrito(UUID clave) {
        return base.get(clave);
    }

    @Override
    public BancoDeEnsayo banco() {
        return banco;
    }
}
