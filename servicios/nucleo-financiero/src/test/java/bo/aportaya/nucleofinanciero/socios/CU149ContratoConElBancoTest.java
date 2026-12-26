package bo.aportaya.nucleofinanciero.socios;

import bo.aportaya.nucleofinanciero.BancoContratado;
import bo.aportaya.nucleofinanciero.EnCaminoAlBanco;
import bo.aportaya.plataforma.pruebas.BancoDeEnsayo;
import bo.aportaya.plataforma.pruebas.ContratoDeQuienPagaPorBanco;
import java.util.UUID;

/** El retiro de un negocio cumple el contrato con el banco (condicion 175). */
class CU149ContratoConElBancoTest extends BaseDeRetiroDeSocio implements ContratoDeQuienPagaPorBanco {

    private final BancoDeEnsayo banco =
            new BancoDeEnsayo(clave -> escrito(clave).enCamino());

    @Override
    public BancoDeEnsayo banco() {
        return banco;
    }

    @Override
    public UUID unPedido() {
        cuentaLista();
        return retirar("300.00", UUID.randomUUID().toString()).salida().ordenRetiroId();
    }

    @Override
    public void mandar(UUID clave) {
        DespachoDeSocios.despacho(retiroCU, new BancoContratado(banco), frenos())
                .despachar(clave, sistema);
    }

    @Override
    public void avisan(UUID clave) {
        DespachoDeSocios.despacho(retiroCU, new BancoContratado(banco), frenos())
                .resolver(clave, sistema);
    }

    @Override
    public Escrito escrito(UUID clave) {
        return EnCaminoAlBanco.escrito(dslFixtura, clave);
    }
}
