package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.infraestructura.RecaudoDiarioRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * El saldo y los dias de mora de una obligacion, para que {@code garantia} declare un incumplimiento sin que el cliente
 * afirme esos numeros (dec9 lote5, H3.S1.M1; regla 98.1.1). Solo la identidad de servicio {@code SERVICIO_GARANTIA} (o el
 * propio backend): la ruta lo exige con {@code @Permiso} y esta clase lo repite por el rol del contexto (AP-CU25-21).
 * Solo cifras: ningun dato de la persona.
 */
@Service
public class ConsultarObligacionParaDeclaracion {

    static final String SERVICIO_GARANTIA = "SERVICIO_GARANTIA";

    private final Datos datos;
    private final RecaudoDiarioRepositorio recaudos;

    public ConsultarObligacionParaDeclaracion(Datos datos, RecaudoDiarioRepositorio recaudos) {
        this.datos = datos;
        this.recaudos = recaudos;
    }

    /** Vacio si la obligacion no existe. */
    @Transactional(readOnly = true)
    public Optional<Obligacion> de(UUID obligacionId, ContextoSesion ctx) {
        if (!ctx.esSistema() && !SERVICIO_GARANTIA.equals(ctx.rol())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(25, 21), "Esta operacion solo la ejecuta el servicio " + SERVICIO_GARANTIA + ".");
        }
        return datos.conContexto(ctx, dsl -> recaudos.obligacionParaDeclaracion(dsl, obligacionId));
    }

    public record Obligacion(
            UUID id,
            UUID grupoId,
            UUID periodoId,
            UUID cupoId,
            UUID participanteId,
            BigDecimal saldoPendiente,
            String moneda,
            int diasMora,
            String estado,
            LocalDate finDeGracia) {}
}
