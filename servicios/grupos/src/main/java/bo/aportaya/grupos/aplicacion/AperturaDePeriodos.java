package bo.aportaya.grupos.aplicacion;

import bo.aportaya.grupos.infraestructura.CalendarioDelGrupoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@code Periodo.abrir()} (modelo 02, B-15): un periodo {@code PROGRAMADO} pasa a {@code ABIERTO} cuando llega su
 * {@code fecha_inicio}.
 *
 * <p>Antes nadie escribia {@code ABIERTO} en {@code grupos.periodo}: el calendario nacia {@code PROGRAMADO} al iniciar el
 * grupo y quedaba asi para siempre, y {@code aportes} se niega a generar obligaciones de un periodo que no esta
 * {@code ABIERTO} (AP-CU21-04). El periodo 1 lo abre {@link CU69IniciarGrupo} en la transaccion del inicio; esta clase
 * abre los siguientes el dia que les toca.
 *
 * <p><b>Supuesto A2 (a confirmar con producto):</b> «el dia que le toca» es su {@code fecha_inicio} en hora de Bolivia, y
 * solo en grupos en curso ({@code CONFORMADO}, {@code ACTIVO}, {@code EN_CURSO}). Idempotente: lo que ya esta abierto
 * no se ve {@code PROGRAMADO} y no se toca; una segunda vuelta el mismo dia no abre nada.
 *
 * <p>Una vuelta repite el {@code UPDATE} hasta que no abre nada, porque abre de a un periodo por grupo (el anterior
 * tiene que haber dejado de estar {@code PROGRAMADO}): un grupo que se quedo atras varios dias se pone al dia en una
 * sola vuelta. Termina siempre: cada pasada saca al menos un periodo de {@code PROGRAMADO} y nada lo devuelve ahi.
 */
@Service
public class AperturaDePeriodos {

    /** El proceso que abre los periodos: fijo, para poder leerlo en el registro. */
    static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-0000000000f5");

    static final ZoneId BOLIVIA = ZoneId.of("America/La_Paz");

    private final Datos datos;
    private final CalendarioDelGrupoRepositorio calendario;
    private final Reloj reloj;

    public AperturaDePeriodos(Datos datos, CalendarioDelGrupoRepositorio calendario, Reloj reloj) {
        this.datos = datos;
        this.calendario = calendario;
        this.reloj = reloj;
    }

    /** Abre los periodos cuyo dia llego, con la fecha de hoy en Bolivia. */
    @Transactional
    public List<UUID> abrirLosDeHoy(Traza traza) {
        return abrirHasta(LocalDate.ofInstant(reloj.ahora(), BOLIVIA), traza);
    }

    /** Abre los periodos con {@code fecha_inicio <= hoy}. Devuelve los que abrio esta vuelta. */
    @Transactional
    public List<UUID> abrirHasta(LocalDate hoy, Traza traza) {
        ContextoSesion ctx = ContextoSesion.deSistema(PROCESO, traza);
        return datos.conContexto(ctx, dsl -> {
            List<UUID> abiertos = new ArrayList<>();
            List<UUID> estaPasada = calendario.abrirLosQueLlegaron(dsl, hoy);
            while (!estaPasada.isEmpty()) {
                abiertos.addAll(estaPasada);
                estaPasada = calendario.abrirLosQueLlegaron(dsl, hoy);
            }
            return List.copyOf(abiertos);
        });
    }
}
