package bo.aportaya.cumplimiento.cribados.infraestructura;

import bo.aportaya.cumplimiento.cribados.dominio.Cotejo;
import bo.aportaya.cumplimiento.cribados.dominio.FuenteDeListas;

/**
 * La fuente de listas de cualquier entorno que no habilito el doble (R0-H2). Mientras los datasets de las listas no
 * se importen desde su fuente (A2-11, regla 97.5.3), no hay contra que cotejar: el cribado falla CERRADO (503 sin fila)
 * en lugar de declarar limpia a una contraparte que nadie coteja.
 */
public final class FuenteDeListasNoConfigurada implements FuenteDeListas {

    @Override
    public Cotejo.Instantanea vigentes() {
        throw new ListasNoDisponibles(
                "No hay fuente de listas restrictivas configurada en este entorno (A2-11): el cribado falla cerrado");
    }

    @Override
    public boolean configurada() {
        return false;
    }
}
