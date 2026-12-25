package bo.aportaya.nucleofinanciero;

import bo.aportaya.nucleofinanciero.infraestructura.RetirosProveedorSimulado;
import bo.aportaya.plataforma.dominio.BancoPagador;
import bo.aportaya.plataforma.pruebas.ContratoDelBancoPagador;
import java.nio.file.Files;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

/** El adaptador HTTP contra el proceso del proveedor simulado: el contrato que va a tener que cumplir el del banco real. */
class CU11RetirosProveedorSimuladoContratoTest implements ContratoDelBancoPagador {

    private ProveedorPythonLocal proceso;
    private BancoPagador banco;

    @BeforeEach
    void arrancar() throws Exception {
        proceso = new ProveedorPythonLocal(Files.createTempDirectory("contrato-del-banco"));
        proceso.arrancar();
        banco = new RetirosProveedorSimulado(
                "simulado", "simulado", proceso.url(), proceso.apiKey, proceso.firma, Duration.ofSeconds(3));
    }

    @AfterEach
    void parar() {
        proceso.close();
    }

    @Override
    public BancoPagador banco() {
        return banco;
    }

    @Override
    public void termina(UUID clave, boolean pagada) throws Exception {
        proceso.resolver(clave, pagada ? "CONFIRMADO" : "RECHAZADO");
    }

    @Override
    public boolean pierdeLaProximaRespuesta() throws Exception {
        proceso.armarFallo("LIQUIDAR_Y_PERDER", 1);
        return true;
    }

    @Override
    public int operaciones() throws Exception {
        return proceso.resumen().get("operaciones").asInt();
    }
}
