package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.dominio.CuadreDelRecaudo;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * F3.S1.M5 · compara el recaudo confirmado del periodo con el saldo que el mayor tiene para el grupo.
 *
 * <p>Supuesto a confirmar con Pablo: se compara contra {@code saldoDelPozo(grupoId, moneda)} (saldo del grupo al
 * momento de preguntar, que coincide con el recaudo del periodo mientras no se haya entregado); si se prefiere el
 * movimiento del periodo, cambia el contrato del puerto, no esta clase.
 */
@Service
public class CuadrarRecaudoConElMayor {

    private final ConsultarRecaudoDelPeriodo recaudo;
    private final SaldoDelPozoEnElMayor mayor;

    public CuadrarRecaudoConElMayor(ConsultarRecaudoDelPeriodo recaudo, SaldoDelPozoEnElMayor mayor) {
        this.recaudo = recaudo;
        this.mayor = mayor;
    }

    public CuadreDelRecaudo.Resultado ejecutar(UUID periodoId, ContextoSesion ctx) {
        var salida = recaudo.ejecutar(periodoId, ctx);
        var moneda = salida.recaudo().confirmado().moneda();
        java.util.Optional<bo.aportaya.plataforma.dominio.Dinero> delMayor;
        try {
            delMayor = mayor.saldoDelPozo(salida.grupoId(), moneda);
        } catch (RuntimeException noSePudo) {
            delMayor = java.util.Optional.empty();
        }
        return CuadreDelRecaudo.comparar(salida.recaudo().confirmado(), delMayor);
    }
}
