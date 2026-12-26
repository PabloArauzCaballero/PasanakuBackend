package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.dominio.Compromiso;
import bo.aportaya.aportes.infraestructura.EstadoDelParticipanteRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Condicion 228 · lo que la persona de la sesion debe y le falta aportar, en todos sus grupos juntos: una pregunta a {@code grupos}
 * y una consulta. Antes {@code nucleo-financiero} preguntaba grupo por grupo, y ver el saldo tardaba mas con cada uno.
 *
 * <p>La pregunta a {@code grupos} va FUERA de la transaccion (invariante 6). Nadie manda una participacion: salen del token.
 */
@Service
public class ConsultarMisCompromisos {

    private static final int REINTENTAR_EN_SEGUNDOS = 5;

    private final Datos datos;
    private final TransactionTemplate lectura;
    private final ParticipacionesDeLaSesion participaciones;
    private final EstadoDelParticipanteRepositorio estados;

    public ConsultarMisCompromisos(
            Datos datos,
            PlatformTransactionManager transacciones,
            ParticipacionesDeLaSesion participaciones,
            EstadoDelParticipanteRepositorio estados) {
        this.datos = datos;
        this.lectura = new TransactionTemplate(transacciones);
        this.lectura.setReadOnly(true);
        this.participaciones = participaciones;
        this.estados = estados;
    }

    /** @return uno por moneda; vacio si no se le pidio nada en ningun grupo. */
    public List<Compromiso> ejecutar(ContextoSesion ctx) {
        var suyas = participaciones
                .consultar()
                .orElseThrow(() -> new ServicioNoDisponible(
                        CodigoError.de(21, 7),
                        "No pudimos ver en que grupos estas. Intentalo de nuevo en un momento.",
                        REINTENTAR_EN_SEGUNDOS));
        return suyas.isEmpty()
                ? List.of()
                : lectura.execute(t -> datos.conContexto(ctx, dsl -> estados.compromisos(dsl, suyas)));
    }
}
