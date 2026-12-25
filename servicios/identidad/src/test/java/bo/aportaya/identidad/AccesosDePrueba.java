package bo.aportaya.identidad;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import bo.aportaya.identidad.infraestructura.AccesoRepositorio;
import java.util.Optional;

/** Doble del repositorio de acceso para lo que no prueba el estado de la cuenta: como en la base, la persona existe y esta activa. */
public final class AccesosDePrueba {

    private AccesosDePrueba() {}

    public static AccesoRepositorio conCuentaActiva() {
        AccesoRepositorio accesos = mock(AccesoRepositorio.class);
        when(accesos.estadoDeLaCuenta(any(), any())).thenReturn(Optional.of("ACTIVO"));
        return accesos;
    }
}
