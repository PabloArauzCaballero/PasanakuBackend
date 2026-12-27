package bo.aportaya.entregas.aplicacion;

import bo.aportaya.entregas.dominio.EsperaCreciente;
import bo.aportaya.entregas.infraestructura.SagaDeEntregaAutomaticaRepositorio;
import bo.aportaya.entregas.infraestructura.SagaDeEntregaAutomaticaRepositorio.Saga;
import bo.aportaya.entregas.infraestructura.TurnoDelGrupoRepositorio;
import bo.aportaya.entregas.infraestructura.TurnoDelGrupoRepositorio.Turno;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Las escrituras LOCALES de la entrega automatica, cada una en su transaccion corta. La pregunta a {@code aportes} va
 * entre ellas, nunca adentro (invariante 6): por eso {@link EntregaAutomatica} no abre transaccion y delega aca.
 */
@Service
public class PasosDeEntregaAutomatica {

    /** Quien consume {@code aportes.periodo_recaudado}, para la marca de eventos ya procesados. */
    public static final String CONSUMIDOR = "entregas.periodo-recaudado";

    /** El proceso que fondea solo: fijo, para poder leerlo en el registro. */
    static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-0000000004a2");

    /** Lo que la saga necesita para fondear: su estado y, si ya llego, el turno del periodo. */
    public record Pendiente(Saga saga, Optional<Turno> turno) {}

    private final Datos datos;
    private final SagaDeEntregaAutomaticaRepositorio sagas;
    private final TurnoDelGrupoRepositorio turnos;
    private final EsperaCreciente espera;
    private final Consumidos consumidos = new Consumidos("entregas");

    @Autowired
    public PasosDeEntregaAutomatica(
            Datos datos,
            SagaDeEntregaAutomaticaRepositorio sagas,
            TurnoDelGrupoRepositorio turnos,
            @Value("${aportaya.entrega-automatica.espera-entre-intentos}") Duration primera,
            @Value("${aportaya.entrega-automatica.espera-maxima}") Duration maxima,
            @Value("${aportaya.entrega-automatica.intentos-en-silencio}") int intentosEnSilencio) {
        this(datos, sagas, turnos, new EsperaCreciente(primera, maxima, intentosEnSilencio));
    }

    protected PasosDeEntregaAutomatica(
            Datos datos,
            SagaDeEntregaAutomaticaRepositorio sagas,
            TurnoDelGrupoRepositorio turnos,
            EsperaCreciente espera) {
        this.datos = datos;
        this.sagas = sagas;
        this.turnos = turnos;
        this.espera = espera;
    }

    /** Marca el evento y registra el aviso en la MISMA transaccion. {@code false} si el evento ya se proceso. */
    @Transactional
    public boolean avisar(UUID eventoId, UUID correlationId, UUID periodoId, UUID grupoId, String motivo) {
        return datos.conContexto(contexto(correlationId.toString()), dsl -> {
            if (!consumidos.registrar(dsl, eventoId, CONSUMIDOR)) {
                return false;
            }
            sagas.avisar(dsl, periodoId, grupoId, motivo, correlationId);
            return true;
        });
    }

    @Transactional
    public Optional<Pendiente> pendiente(UUID periodoId) {
        return datos.conContexto(contexto(UUID.randomUUID().toString()), dsl -> sagas.delPeriodo(dsl, periodoId)
                .filter(s -> "INICIADA".equals(s.estado()))
                .map(s -> new Pendiente(s, turnos.delPeriodo(dsl, periodoId))));
    }

    @Transactional
    public boolean cerrar(UUID periodoId, String estado, int paso, String correlationId) {
        return datos.conContexto(contexto(correlationId), dsl -> sagas.cerrar(dsl, periodoId, estado, paso));
    }

    /** Un rechazo definitivo: la saga no se vuelve a probar sola. */
    @Transactional
    public boolean fallar(UUID periodoId, String motivo, String correlationId) {
        return datos.conContexto(contexto(correlationId), dsl -> sagas.fallar(dsl, periodoId, motivo));
    }

    @Transactional
    public void postergar(UUID periodoId, String correlationId) {
        datos.conContexto(contexto(correlationId), dsl -> {
            sagas.tocar(dsl, periodoId);
            return null;
        });
    }

    /**
     * Un intento que fallo por algo que puede pasar: se vuelve a probar, cada vez mas espaciado. {@code true} si con este
     * ya la tiene que ver una persona.
     */
    @Transactional
    public boolean reintentar(Saga saga, String motivo, OffsetDateTime ahora) {
        int intento = saga.intentos() + 1;
        boolean aLaVista = espera.aLaVista(intento);
        return datos.conContexto(contexto(saga.correlationId()), dsl -> {
            sagas.reintentar(dsl, saga.periodoId(), intento, motivo, ahora.plus(espera.tras(intento)), aLaVista);
            return aLaVista;
        });
    }

    /** La espera de un turno sin dueño: queda escrita en la saga, para poder listar que periodos tienen plata retenida. */
    @Transactional
    public void retener(UUID periodoId, String correlationId) {
        datos.conContexto(contexto(correlationId), dsl -> {
            sagas.retener(dsl, periodoId);
            return null;
        });
    }

    /** Cuantos periodos recaudados esperan porque su turno no tiene dueño. */
    @Transactional
    public int retenidas() {
        return datos.conContexto(contexto(UUID.randomUUID().toString()), sagas::retenidas);
    }

    /** Cuantas siguen fallando despues de los intentos en silencio, y cuantas terminaron en un rechazo definitivo. */
    @Transactional
    public int atascadas() {
        return datos.conContexto(contexto(UUID.randomUUID().toString()), sagas::atascadas);
    }

    @Transactional
    public int fallidas() {
        return datos.conContexto(contexto(UUID.randomUUID().toString()), sagas::fallidas);
    }

    @Transactional
    public List<UUID> iniciadas(OffsetDateTime antesDe, OffsetDateTime ahora, int limite) {
        return datos.conContexto(
                contexto(UUID.randomUUID().toString()), dsl -> sagas.iniciadas(dsl, antesDe, ahora, limite));
    }

    static ContextoSesion contexto(String correlationId) {
        return ContextoSesion.deSistema(PROCESO, new Traza(correlationId));
    }
}
