package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.infraestructura.ReembolsosPorDevolverRepositorio;
import bo.aportaya.aportes.infraestructura.ReembolsosPorDevolverRepositorio.PorDevolver;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** CU-19 · lo aprobado que todavia no llego, del mas viejo al mas nuevo. Solo lectura: no mueve plata. */
@Service
public class ReembolsosPorDevolver {

    private final Datos datos;
    private final ReembolsosPorDevolverRepositorio repositorio;

    public ReembolsosPorDevolver(Datos datos, ReembolsosPorDevolverRepositorio repositorio) {
        this.datos = datos;
        this.repositorio = repositorio;
    }

    @Transactional(readOnly = true)
    public Pagina listar(OffsetDateTime despuesDe, UUID despuesDeId, int limite, ContextoSesion ctx) {
        // Uno de mas: dice si hay otra pagina sin contar la tabla.
        var filas = datos.conContexto(ctx, dsl -> repositorio.pagina(dsl, despuesDe, despuesDeId, limite + 1));
        boolean hayMas = filas.size() > limite;
        return new Pagina(hayMas ? filas.subList(0, limite) : filas, hayMas);
    }

    public record Pagina(List<PorDevolver> items, boolean hayMas) {}
}
