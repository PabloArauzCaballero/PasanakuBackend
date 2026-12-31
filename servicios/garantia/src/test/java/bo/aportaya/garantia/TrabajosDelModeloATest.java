package bo.aportaya.garantia;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import bo.aportaya.garantia.aplicacion.CierreConReintento;
import bo.aportaya.garantia.aplicacion.CoberturaDeLasVencidas;
import bo.aportaya.garantia.aplicacion.SolvenciaPeriodicaDeLosFondos;
import bo.aportaya.garantia.trabajos.TrabajosDelModeloA;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Cada tarea programada llama a su regla. Las reglas son dobles: tienen sus propias pruebas contra la base. */
class TrabajosDelModeloATest {

    @Test
    @DisplayName("correcto: las tres tareas llaman a la cobertura, al cierre frenado y a la solvencia")
    void llamanASuRegla() {
        var cobertura = mock(CoberturaDeLasVencidas.class);
        var cierre = mock(CierreConReintento.class);
        var solvencia = mock(SolvenciaPeriodicaDeLosFondos.class);
        var trabajos = new TrabajosDelModeloA(cobertura, solvencia, cierre);

        trabajos.cubrirLasVencidas();
        trabajos.reintentarLosCierres();
        trabajos.evaluarLaSolvencia();

        verify(cobertura).cubrirTodas();
        verify(cierre).reintentarLosFrenados();
        verify(solvencia).evaluarTodos(any());
    }
}
