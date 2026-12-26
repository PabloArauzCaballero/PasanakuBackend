package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.ControlDeSaldosRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.ControlDeSaldosRepositorio.Resultado;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.ZoneOffset;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * R-CTB-22 · el saldo guardado de cada cuenta contable, contra la suma del mayor.
 *
 * <p>El mayor es la unica verdad y ningun caso de uso decide con el saldo guardado. Este control prueba que el guardado sigue
 * diciendo lo mismo. No corrige: una diferencia es un sintoma, y la mira Contabilidad. Mientras exista, la base no deja cerrar
 * el mes.
 */
@Service
public class ControlarSaldosContables {

    private final Datos datos;
    private final ControlDeSaldosRepositorio control;
    private final Reloj reloj;

    public ControlarSaldosContables(Datos datos, ControlDeSaldosRepositorio control, Reloj reloj) {
        this.datos = datos;
        this.control = control;
        this.reloj = reloj;
    }

    @Transactional
    public Resultado correr(ContextoSesion sistema) {
        return datos.conContexto(
                sistema, dsl -> control.comparar(dsl, reloj.ahora().atOffset(ZoneOffset.UTC)));
    }
}
