package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * H1.S2.M2 · el saldo pendiente y los dias de mora de una obligacion, calculados por su DUENO (supuesto a confirmar con
 * Pablo). {@code garantia} declara un incumplimiento sin que quien lo pide afirme el monto ni los dias (regla 98.1.1).
 *
 * <p>Dias de mora = dias entre el fin de la gracia y hoy (reloj del servidor), {@code 0} si la gracia no vencio o la
 * obligacion esta saldada: el mismo calculo con el que {@link MoraDeCuotasVencidas} publica {@code aportes.cuota_en_mora}.
 * Solo la identidad de servicio {@code SERVICIO_GARANTIA} (o el propio backend): la ruta lo exige con {@code @Permiso} y
 * esta clase lo repite por el rol del contexto (AP-CU25-21). No escribe nada.
 */
@Service
public class ConsultarHechosDeLaObligacion {

    static final String SERVICIO_GARANTIA = "SERVICIO_GARANTIA";

    private final Datos datos;
    private final ObligacionRepositorio obligaciones;
    private final Reloj reloj;

    public ConsultarHechosDeLaObligacion(Datos datos, ObligacionRepositorio obligaciones, Reloj reloj) {
        this.datos = datos;
        this.obligaciones = obligaciones;
        this.reloj = reloj;
    }

    @Transactional(readOnly = true)
    public Optional<Hechos> de(UUID obligacionId, ContextoSesion ctx) {
        if (!ctx.esSistema() && !SERVICIO_GARANTIA.equals(ctx.rol())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(25, 21), "Esta operacion solo la ejecuta el servicio " + SERVICIO_GARANTIA + ".");
        }
        LocalDate hoy = reloj.hoy();
        return datos.conContexto(ctx, dsl -> obligaciones.ver(dsl, obligacionId))
                .map(o -> {
                    Dinero pendiente = o.saldo().pendiente();
                    long dias = 0;
                    if (!pendiente.esCero() && o.finDeGracia() != null && hoy.isAfter(o.finDeGracia())) {
                        dias = ChronoUnit.DAYS.between(o.finDeGracia(), hoy);
                    }
                    return new Hechos(
                            o.id(),
                            o.grupoId(),
                            o.periodoId(),
                            o.cupoId(),
                            o.participanteId(),
                            o.tipo(),
                            o.estado(),
                            pendiente,
                            (int) dias);
                });
    }

    public record Hechos(
            UUID obligacionId,
            UUID grupoId,
            UUID periodoId,
            UUID cupoId,
            UUID participanteId,
            String tipo,
            String estado,
            Dinero saldoPendiente,
            int diasMora) {}
}
