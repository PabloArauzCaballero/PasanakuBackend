package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.aplicacion.CU19ReembolsarPago.EntradaReembolso;
import bo.aportaya.aportes.aplicacion.CU19ReembolsarPago.SalidaSolicitud;
import bo.aportaya.aportes.dominio.MotivoDeReembolso;
import bo.aportaya.aportes.dominio.RecargoImprocedente;
import bo.aportaya.aportes.infraestructura.RecargoPorDescargoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-19 · la lista de Tesoreria con los recargos que se pagaron y no correspondian (CU-25). Tesoreria pide la devolucion por
 * todo lo que falta; la aprueba otra persona por la ruta de siempre ({@code aprobarReembolso}), que es la que mueve la plata.
 */
@Service
public class DevolverRecargoPorDescargo {

    private final Datos datos;
    private final RecargoPorDescargoRepositorio recargos;
    private final CU19ReembolsarPago cu19;
    private final CanalesDeReembolso canales;

    public DevolverRecargoPorDescargo(
            Datos datos, RecargoPorDescargoRepositorio recargos, CU19ReembolsarPago cu19, CanalesDeReembolso canales) {
        this.datos = datos;
        this.recargos = recargos;
        this.cu19 = cu19;
        this.canales = canales;
    }

    @Transactional(readOnly = true)
    public List<RecargoImprocedente> listar(Optional<UUID> despuesDe, int limite, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> recargos.porDevolver(dsl, Optional.empty(), despuesDe, limite));
    }

    /** CU-19 devuelve a la billetera: lo que no salio de ella queda en la lista y se resuelve con la persona. */
    public boolean sePuedePedir(RecargoImprocedente p) {
        return canales.admite(p.canal());
    }

    /** El importe lo pone el servidor. CU-19 toma el candado y vuelve a mirar cuanto queda: dos pedidos no suman de mas. */
    @Transactional
    public SalidaSolicitud pedir(UUID pagoId, UUID clave, ContextoSesion ctx) {
        var pago =
                datos
                        .conContexto(ctx, dsl -> recargos.porDevolver(dsl, Optional.of(pagoId), Optional.empty(), 1))
                        .stream()
                        .findFirst()
                        .orElseThrow(() -> new ErrorDeNegocio(
                                CodigoError.de(25, 18), "Ese pago no es de un recargo que haya que devolver."));
        return cu19.solicitar(
                new EntradaReembolso(pagoId, pago.monto(), MotivoDeReembolso.DESCARGO_ACEPTADO, clave.toString()), ctx);
    }
}
