package bo.aportaya.aportes.dominio;

import bo.aportaya.plataforma.dominio.Dinero;
import java.util.Optional;

/**
 * F3.S1.M5 · el cuadre entre lo que {@code aportes} cuenta como confirmado ({@code monto_pagado}) y lo que el mayor
 * tiene. Dos fuentes para el mismo numero discrepan tarde o temprano (regla 91.1.5): esto lo hace visible en vez de
 * esconderlo. Funcion pura.
 *
 * <p>{@code SIN_MAYOR} no es {@code CUADRA}: si el dueño del mayor no respondio, el recaudo no esta confirmado por el
 * mayor y quien decide con dinero no puede tratarlo como tal.
 */
public final class CuadreDelRecaudo {

    public enum Veredicto {
        CUADRA,
        DIFIERE,
        SIN_MAYOR
    }

    public record Resultado(Veredicto veredicto, Dinero deAportes, Optional<Dinero> delMayor, Dinero diferencia) {}

    private CuadreDelRecaudo() {}

    public static Resultado comparar(Dinero deAportes, Optional<Dinero> delMayor) {
        if (delMayor.isEmpty()) {
            return new Resultado(Veredicto.SIN_MAYOR, deAportes, delMayor, Dinero.cero(deAportes.moneda()));
        }
        Dinero mayor = delMayor.get();
        if (mayor.moneda() != deAportes.moneda()) {
            throw new IllegalArgumentException("El cuadre no suma monedas distintas sin tipo de cambio.");
        }
        Dinero diferencia = deAportes.menos(mayor);
        return new Resultado(
                diferencia.esCero() ? Veredicto.CUADRA : Veredicto.DIFIERE, deAportes, delMayor, diferencia);
    }
}
