package bo.aportaya.cumplimiento.cribados;

import bo.aportaya.cumplimiento.cribados.dominio.CriteriosDeCotejo;
import bo.aportaya.cumplimiento.cribados.dominio.CriteriosDelCribado;
import java.util.Optional;

/** Configuracion SINTETICA de prueba: no es la de Cumplimiento, que no esta en el repositorio. */
final class CriteriosSinteticos {

    static final int DIAS_DE_VIGENCIA = 90;

    static final CriteriosDeCotejo VALORES = CriteriosDeCotejo.leer(
                    "0.85",
                    "DOCUMENTO;NOMBRE+NUMERO;NOMBRE+FECHA;NUMERO+FECHA",
                    "NOMBRE;NUMERO",
                    "srl;sa;ltda;sociedad anonima;sociedad de responsabilidad limitada",
                    String.valueOf(DIAS_DE_VIGENCIA))
            .orElseThrow();

    static final CriteriosDelCribado CRIBADO = new CriteriosDelCribado(Optional.of(VALORES));

    static final CriteriosDelCribado SIN_CONFIGURAR = new CriteriosDelCribado(Optional.empty());

    private CriteriosSinteticos() {}
}
