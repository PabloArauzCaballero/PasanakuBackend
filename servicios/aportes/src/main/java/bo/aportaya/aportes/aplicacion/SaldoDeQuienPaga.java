package bo.aportaya.aportes.aplicacion;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.util.Optional;

/** Cuanto tiene disponible la persona de la sesion. Lo sabe {@code nucleo-financiero}, que lo calcula del libro (91.1.5). */
public interface SaldoDeQuienPaga {

    /** Vacio si no se pudo saber: NUNCA se lee como saldo cero ni como que alcanza. */
    Optional<Dinero> disponible(Moneda moneda);
}
