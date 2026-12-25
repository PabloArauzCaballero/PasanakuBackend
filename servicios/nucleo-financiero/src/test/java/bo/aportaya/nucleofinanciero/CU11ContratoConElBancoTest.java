package bo.aportaya.nucleofinanciero;

import bo.aportaya.nucleofinanciero.aplicacion.RetirosConProveedor;
import bo.aportaya.plataforma.pruebas.BancoDeEnsayo;
import bo.aportaya.plataforma.pruebas.ContratoDeQuienPagaPorBanco;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

/** El retiro de una persona cumple el contrato con el banco (condicion 175), con PostgreSQL y los casos de uso reales. */
class CU11ContratoConElBancoTest extends BaseDeBilletera implements ContratoDeQuienPagaPorBanco {

    private final BancoDeEnsayo banco =
            new BancoDeEnsayo(clave -> escrito(clave).enCamino());
    private final RetirosConProveedor flujo = FlujosDePrueba.retiros(new BancoContratado(banco));
    private EscenarioDeRetiro e;

    @BeforeEach
    void preparado() {
        e = EscenarioDeRetiro.con("1000.00");
    }

    @AfterEach
    void limpiar() {
        fixtura.limpiarBilleteras();
    }

    @Override
    public BancoDeEnsayo banco() {
        return banco;
    }

    @Override
    public UUID unPedido() {
        return e.solicitar("banco-" + UUID.randomUUID(), "400.00", "5.00").ordenRetiroId();
    }

    @Override
    public void mandar(UUID clave) {
        flujo.despachar(clave, e.ctx());
    }

    @Override
    public void avisan(UUID clave) {
        flujo.resolver(clave, e.ctx());
    }

    @Override
    public Escrito escrito(UUID clave) {
        return EnCaminoAlBanco.escrito(dslFixtura, clave);
    }
}
