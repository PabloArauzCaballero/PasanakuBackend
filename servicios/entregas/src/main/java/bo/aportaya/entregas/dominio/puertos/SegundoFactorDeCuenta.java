package bo.aportaya.entregas.dominio.puertos;

import bo.aportaya.entregas.dominio.LigaduraDeCuenta;

/** Si la persona confirmo ESTO con su segundo factor. La evidencia la emite {@code identidad}. */
public interface SegundoFactorDeCuenta {

    boolean confirma(String evidencia, LigaduraDeCuenta acto);
}
