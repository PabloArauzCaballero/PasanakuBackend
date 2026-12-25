package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.infraestructura.ClaveDePagoRepositorio;
import bo.aportaya.aportes.infraestructura.PagoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ConflictoDeEstado;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Condicion 194 · que paso con el pago de una cuota que no contesto. Si el pago existe, dice como esta; si no, cierra la clave, y el
 * pedido demorado que llegue despues se rechaza. **Preguntar cierra.**
 *
 * <p>Con la cuota bloqueada, igual que el pago ({@link CU21CobrarAporte}): el que la tomo primero termina primero. Que la cuota sea de
 * quien pregunta ya lo comprobo la web, como al pagar.
 */
@Service
public class CU21CerrarClave {

    private static final CodigoError EN_CURSO = CodigoError.de(0, 2);

    private final Datos datos;
    private final PagoRepositorio pagos;
    private final ClaveDePagoRepositorio claves;

    public CU21CerrarClave(Datos datos, PagoRepositorio pagos, ClaveDePagoRepositorio claves) {
        this.datos = datos;
        this.pagos = pagos;
        this.claves = claves;
    }

    /** @return el pago que hizo esa clave; vacio si no lo hizo y ya no lo va a hacer. */
    @Transactional
    public Optional<Hecho> cerrar(UUID obligacionId, String clave, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            if (!claves.bloquearCuota(dsl, obligacionId)) {
                throw new ConflictoDeEstado(
                        EN_CURSO, "Esa cuota se esta procesando. Volve a preguntar en unos segundos.");
            }
            var hecho = pagos.porClaveIdempotencia(dsl, obligacionId, clave)
                    .flatMap(id -> pagos.ver(dsl, id))
                    .map(p -> new Hecho(p.id(), p.estado(), p.monto()));
            if (hecho.isEmpty()) {
                claves.cerrar(dsl, obligacionId, clave, ctx.usuarioId());
            }
            return hecho;
        });
    }

    /** @param estado EN_PROCESO: falta el debito. RECHAZADO o REVERSADO: la plata no salio o volvio. */
    public record Hecho(UUID pagoId, String estado, Dinero monto) {}
}
