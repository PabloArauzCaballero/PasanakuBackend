package bo.aportaya.grupos.aplicacion;

import bo.aportaya.grupos.infraestructura.CalendarioDelGrupoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@code Periodo.abrir()} (modelo 02, B-15): un periodo {@code PROGRAMADO} pasa a {@code ABIERTO} cuando llega su
 * {@code fecha_inicio}, y en la misma transaccion se publica {@code grupos.periodo_abierto} (R8-01) para que
 * {@code aportes} genere sus cuotas sin que nadie las pida a mano.
 *
 * <p>Antes nadie escribia {@code ABIERTO} en {@code grupos.periodo}: el calendario nacia {@code PROGRAMADO} al iniciar el
 * grupo y quedaba asi para siempre, y {@code aportes} se niega a generar obligaciones de un periodo que no esta
 * {@code ABIERTO} (AP-CU21-04). El periodo 1 lo abre {@link CU69IniciarGrupo} en la transaccion del inicio; esta clase
 * abre los siguientes el dia que les toca.
 *
 * <p><b>Supuesto A2 (a confirmar con producto):</b> «el dia que le toca» es su {@code fecha_inicio} en hora de Bolivia
 * ({@link Reloj#hoy()}), y solo en grupos en curso ({@code CONFORMADO}, {@code ACTIVO}, {@code EN_CURSO}). Idempotente:
 * lo que ya esta abierto no se ve {@code PROGRAMADO} y no se toca; una segunda vuelta el mismo dia no abre nada.
 *
 * <p>Una vuelta repite el {@code UPDATE} hasta que no abre nada, porque abre de a un periodo por grupo (el anterior tiene
 * que haber dejado de estar {@code PROGRAMADO}): un grupo atrasado se pone al dia en una sola vuelta. <b>Tope (R8-03):</b>
 * cada pasada abre al menos uno de los periodos por abrir que habia al empezar, asi que nunca hacen falta mas pasadas que
 * esos mas una. Pasarse significa que el {@code UPDATE} devuelve filas que no saca de {@code PROGRAMADO}: se corta con
 * excepcion y la transaccion entera se revierte (ni aperturas ni eventos a medias). Ademas, la transaccion tiene tiempo
 * maximo ({@code aportaya.grupos.trabajos.apertura-periodos.timeout-segundos}).
 */
@Service
public class AperturaDePeriodos {

    /** El proceso que abre los periodos: fijo y propio (R8-08), para poder leerlo en el registro. */
    static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-0000000000b5");

    private final Datos datos;
    private final CalendarioDelGrupoRepositorio calendario;
    private final Reloj reloj;
    private final Outbox outbox;

    public AperturaDePeriodos(Datos datos, CalendarioDelGrupoRepositorio calendario, Reloj reloj, Outbox outbox) {
        this.datos = datos;
        this.calendario = calendario;
        this.reloj = reloj;
        this.outbox = outbox;
    }

    /** Abre los periodos cuyo dia llego, con la fecha de hoy en Bolivia. */
    @Transactional(timeoutString = "${aportaya.grupos.trabajos.apertura-periodos.timeout-segundos:120}")
    public List<UUID> abrirLosDeHoy(Traza traza) {
        return abrirHasta(reloj.hoy(), traza);
    }

    /** Abre los periodos con {@code fecha_inicio <= hoy}. Devuelve los que abrio esta vuelta. */
    @Transactional(timeoutString = "${aportaya.grupos.trabajos.apertura-periodos.timeout-segundos:120}")
    public List<UUID> abrirHasta(LocalDate hoy, Traza traza) {
        ContextoSesion ctx = ContextoSesion.deSistema(PROCESO, traza);
        UUID correlacion = UUID.fromString(traza.id());
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ctx, dsl -> {
            int pasadasPosibles = calendario.porAbrir(dsl, hoy) + 1;
            List<UUID> abiertos = new ArrayList<>();
            for (int pasada = 1; ; pasada++) {
                if (pasada > pasadasPosibles) {
                    throw new IllegalStateException("La apertura de periodos no termino en " + pasadasPosibles
                            + " pasadas: el UPDATE devuelve periodos que no deja ABIERTO.");
                }
                List<UUID> estaPasada = calendario.abrirLosQueLlegaron(dsl, hoy);
                if (estaPasada.isEmpty()) {
                    break;
                }
                for (UUID periodo : estaPasada) {
                    PublicacionDePeriodoAbierto.emitir(dsl, outbox, periodo, ahora, correlacion);
                }
                abiertos.addAll(estaPasada);
            }
            return List.copyOf(abiertos);
        });
    }
}
