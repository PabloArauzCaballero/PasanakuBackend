package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.ControlContableRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.ControlContableRepositorio.Control;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Duration;
import java.time.ZoneOffset;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-230 · Comparar el libro con las billeteras y con el banco (R-CTB-25).
 *
 * <p>No corrige: una diferencia es un sintoma. La que sigue en la corrida siguiente abre un caso (R-CTB-26); con una sola no
 * alcanza, porque algunos asientos llegan por mensaje un momento despues que su movimiento.
 */
@Service
public class CU230ControlarElLibro {

    private final Datos datos;
    private final ControlContableRepositorio control;
    private final Reloj reloj;
    private final Duration espera;
    private final Duration vigencia;

    public CU230ControlarElLibro(
            Datos datos,
            ControlContableRepositorio control,
            Reloj reloj,
            @Value("${aportaya.contabilidad.control-diario.espera-para-confirmar}") Duration espera,
            @Value("${aportaya.contabilidad.control-diario.vigencia-de-la-anterior}") Duration vigencia) {
        if (espera.isNegative() || espera.isZero() || vigencia.compareTo(espera) <= 0) {
            throw new IllegalStateException(
                    "control-diario: la vigencia tiene que ser mayor que la espera, y la espera que cero");
        }
        this.datos = datos;
        this.control = control;
        this.reloj = reloj;
        this.espera = espera;
        this.vigencia = vigencia;
    }

    @Transactional
    public Corrida correr(ContextoSesion sistema) {
        var ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(sistema, dsl -> {
            var corrida = control.correr(dsl, ahora, espera, vigencia);
            return new Corrida(corrida, control.abrirCasos(dsl, corrida.id(), ahora));
        });
    }

    public record Corrida(Control control, int casosNuevos) {}
}
