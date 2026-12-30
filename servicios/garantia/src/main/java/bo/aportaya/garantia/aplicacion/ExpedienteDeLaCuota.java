package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.garantia.infraestructura.ReemplazoDeExpedientes;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Si una cuota ya tiene su expediente. Repetir una declaracion ya hecha devuelve ese, aunque despues se haya pagado. Uno
 * anulado por error nuestro no cuenta: se puede reemplazar (R-GAR-30).
 */
@Service
public class ExpedienteDeLaCuota {

    private final Datos datos;
    private final ExpedienteRepositorio expedientes;
    private final ReemplazoDeExpedientes reemplazos = new ReemplazoDeExpedientes();

    public ExpedienteDeLaCuota(Datos datos, ExpedienteRepositorio expedientes) {
        this.datos = datos;
        this.expedientes = expedientes;
    }

    @Transactional(readOnly = true)
    public boolean existe(UUID obligacionId, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> expedientes
                .porObligacion(dsl, obligacionId)
                .filter(e -> !reemplazos.sePuedeReemplazar(dsl, e.id(), !ctx.esSistema()))
                .isPresent());
    }
}
