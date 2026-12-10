package bo.aportaya.aportes;

import bo.aportaya.aportes.aplicacion.SaldoDelPozoDelMayor;
import bo.aportaya.plataforma.dominio.Dinero;
import java.util.Optional;

/**
 * DOBLE declarado del mayor (H3.S1.M5): responde siempre un saldo enorme, de modo que NO limita lo confirmado. Lo usan las
 * pruebas que miden el calculo del recaudo desde las obligaciones y no la lectura del mayor; esa tiene sus propias pruebas
 * (CU132RecaudoDelMayorTest, SaldoDelPozoPorHttpTest). No es el mayor real.
 */
final class MayorSinTope {

    static final SaldoDelPozoDelMayor DOBLE = (grupoId, moneda) -> Optional.of(Dinero.de("1000000000.00", moneda));

    private MayorSinTope() {}
}
