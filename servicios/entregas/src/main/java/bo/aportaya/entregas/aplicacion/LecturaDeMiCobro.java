package bo.aportaya.entregas.aplicacion;

import bo.aportaya.entregas.infraestructura.LecturaDeEntregasRepositorio;
import bo.aportaya.entregas.infraestructura.LecturaDelBeneficiarioRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * La mitad LOCAL de {@link ConsultarMiCobro}: una transaccion que lee la entrega, sus deducciones y la cuenta destino de
 * quien consulta, y deja el rastro de la lectura. La pertenencia ya la confirmo grupos, afuera.
 */
@Service
public class LecturaDeMiCobro {

    private final Datos datos;
    private final LecturaDelBeneficiarioRepositorio lecturas;
    private final LecturaDeEntregasRepositorio deducciones;
    private final Reloj reloj;

    public LecturaDeMiCobro(
            Datos datos,
            LecturaDelBeneficiarioRepositorio lecturas,
            LecturaDeEntregasRepositorio deducciones,
            Reloj reloj) {
        this.datos = datos;
        this.lecturas = lecturas;
        this.deducciones = deducciones;
        this.reloj = reloj;
    }

    @Transactional
    public ConsultarMiCobro.MiCobro leer(UUID grupoId, UUID participanteId, String ip, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            var enProceso = lecturas.turnoEnProceso(dsl, grupoId, participanteId, reloj.hoy());
            var entrega = lecturas.miEntrega(dsl, grupoId, participanteId, enProceso);
            var lineas = entrega.map(x -> deducciones.deducciones(dsl, x.id())).orElse(List.of());
            var cuenta = lecturas.miCuenta(dsl, ctx.usuarioId());
            lecturas.registrarLectura(
                    dsl, ctx.usuarioId(), grupoId, ip, reloj.ahora().atOffset(ZoneOffset.UTC));
            return new ConsultarMiCobro.MiCobro(grupoId, cuenta, entrega, lineas, enProceso);
        });
    }
}
