package bo.aportaya.cumplimiento;

import bo.aportaya.cumplimiento.aplicacion.CU52AtenderReclamo.EntradaReclamo;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;

/** CU-52 · el escenario comun: una persona con un punto de reclamo y quien lo atiende. */
abstract class BaseDeReclamoCU52 extends BaseDeCumplimiento {

    protected static final String DESCRIPCION =
            "Me cobraron una comision que no figura en el tarifario publicado del mes.";

    protected UUID usuario;
    protected String punto;
    protected ContextoSesion ctx;
    protected ContextoSesion atiende;

    @BeforeEach
    void escenario() {
        atiende = quienAtiende();
        usuario = fixtura.usuario();
        punto = "APP-" + UUID.randomUUID().toString().substring(0, 8);
        gobiernoFixtura.puntoDeReclamo(punto, "APP", true);
        ctx = ContextoSesion.de(
                usuario, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }

    protected EntradaReclamo reclamo(String monto) {
        return new EntradaReclamo(
                usuario,
                punto,
                "COMISION",
                "BILLETERA",
                monto == null ? null : new BigDecimal(monto),
                DESCRIPCION,
                "APP");
    }
}
