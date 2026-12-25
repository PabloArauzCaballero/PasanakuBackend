package bo.aportaya.entregas.aplicacion;

import bo.aportaya.entregas.dominio.LecturaDeEntrega.MiCuenta;
import bo.aportaya.entregas.infraestructura.LecturaDelBeneficiarioRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.ZoneOffset;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CORR-A H2 · «Mi cuenta de cobro» en el perfil: la misma cuenta que ve «Cobrar mi turno» ({@code miCuenta}: la
 * principal, o la ultima verificada), sin pasar por un grupo. Solo el enmascarado; la persona sale del token. La lectura
 * deja su rastro (regla 90.2.7) en la misma transaccion.
 */
@Service
public class ConsultarMiCuentaDeCobro {

    private final Datos datos;
    private final LecturaDelBeneficiarioRepositorio lecturas;
    private final Reloj reloj;

    public ConsultarMiCuentaDeCobro(Datos datos, LecturaDelBeneficiarioRepositorio lecturas, Reloj reloj) {
        this.datos = datos;
        this.lecturas = lecturas;
        this.reloj = reloj;
    }

    @Transactional
    public Optional<MiCuenta> ver(String ip, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            var cuenta = lecturas.miCuenta(dsl, ctx.usuarioId());
            lecturas.registrarLecturaDeCuenta(
                    dsl, ctx.usuarioId(), ip, reloj.ahora().atOffset(ZoneOffset.UTC));
            return cuenta;
        });
    }
}
