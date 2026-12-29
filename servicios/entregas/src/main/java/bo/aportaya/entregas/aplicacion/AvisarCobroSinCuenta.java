package bo.aportaya.entregas.aplicacion;

import bo.aportaya.entregas.dominio.CuentaParaCobrar;
import bo.aportaya.entregas.dominio.CuentaParaCobrar.Momento;
import bo.aportaya.entregas.dominio.CuentaParaCobrar.Plazos;
import bo.aportaya.entregas.dominio.puertos.TitularDelTurno;
import bo.aportaya.entregas.infraestructura.DesembolsoRepositorio;
import bo.aportaya.entregas.infraestructura.SeguimientoDelCobroRepositorio;
import bo.aportaya.entregas.infraestructura.SeguimientoDelCobroRepositorio.Seguimiento;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

/**
 * Condicion 170 · si a quien le toca cobrar le falta la cuenta, publica {@code entregas.cobro_sin_cuenta}: unos dias antes,
 * cuando el pozo ya espera y una vez mas despues. No mueve plata ni cambia la entrega.
 *
 * <p>Depende SOLO de sus cuentas ({@link CuentaParaCobrar}). No consulta si hay otra razon para la espera, ni siquiera para
 * callarse: el silencio la distinguiria del resto del grupo.
 */
@Service
public class AvisarCobroSinCuenta {

    static final String TIPO = "entregas.cobro_sin_cuenta";
    static final String CONSUMIDOR = "entregas.periodo-abierto";

    /** El proceso que avisa: fijo, para poder leerlo en el registro. */
    static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-0000000004a4");

    private static final Logger BITACORA = LoggerFactory.getLogger(AvisarCobroSinCuenta.class);

    /** Lo que se usa de {@code grupos.periodo_abierto}. */
    public record PeriodoAbierto(
            UUID eventoId, UUID correlationId, UUID periodoId, String moneda, LocalDate fechaLimitePago) {}

    private record Aviso(Seguimiento de, CuentaParaCobrar cuenta, Momento momento) {}

    private final Datos datos;
    private final TransactionOperations transaccion;
    private final SeguimientoDelCobroRepositorio seguimientos;
    private final DesembolsoRepositorio desembolsos;
    private final TitularDelTurno titulares;
    private final Outbox outbox;
    private final Reloj reloj;
    private final Plazos plazos;
    private final Consumidos consumidos = new Consumidos("entregas");

    public AvisarCobroSinCuenta(
            Datos datos,
            TransactionOperations transaccion,
            SeguimientoDelCobroRepositorio seguimientos,
            DesembolsoRepositorio desembolsos,
            TitularDelTurno titulares,
            Outbox outbox,
            Reloj reloj,
            @Value("${aportaya.cobro-sin-cuenta.dias-antes}") int diasAntes,
            @Value("${aportaya.cobro-sin-cuenta.dias-hasta-el-recordatorio}") int diasHastaElRecordatorio) {
        this.datos = datos;
        this.transaccion = transaccion;
        this.seguimientos = seguimientos;
        this.desembolsos = desembolsos;
        this.titulares = titulares;
        this.outbox = outbox;
        this.reloj = reloj;
        this.plazos = new Plazos(diasAntes, diasHastaElRecordatorio);
    }

    /** {@code false} si el evento o el periodo ya estaban. */
    public boolean abrir(PeriodoAbierto evento) {
        return enTransaccion(
                evento.correlationId(),
                dsl -> consumidos.registrar(dsl, evento.eventoId(), CONSUMIDOR)
                        && seguimientos.abrir(dsl, evento.periodoId(), evento.moneda(), evento.fechaLimitePago()));
    }

    /** Una vuelta. Uno que falla no frena a los demas. Devuelve cuantos avisos publico. */
    public int correr(int tanda, Duration entreMiradas) {
        UUID corrida = UUID.randomUUID();
        List<UUID> periodos = enTransaccion(corrida, dsl -> {
            seguimientos.cerrarLosTerminados(dsl);
            seguimientos.abrirLosQueEsperan(dsl);
            seguimientos.empezarDeCeroSiCambioElTitular(dsl, Optional.empty());
            return seguimientos.porMirar(
                    dsl,
                    reloj.hoy(),
                    reloj.hoy().plusDays(plazos.antes()),
                    reloj.ahora().minus(entreMiradas).atOffset(ZoneOffset.UTC),
                    tanda);
        });
        int publicados = 0;
        for (UUID periodo : periodos) {
            try {
                publicados += avisar(periodo) ? 1 : 0;
            } catch (RuntimeException e) {
                BITACORA.error("cobro sin cuenta del periodo {}: fallo el paso", periodo, e);
            }
        }
        return publicados;
    }

    public int esperandoCuenta() {
        return enTransaccion(UUID.randomUUID(), seguimientos::esperandoCuenta);
    }

    /** Mira un periodo y, si toca, publica. Repetirlo no publica dos veces. */
    public boolean avisar(UUID periodoId) {
        UUID correlacion = UUID.randomUUID();
        Optional<Aviso> toca = enTransaccion(correlacion, dsl -> {
            seguimientos.empezarDeCeroSiCambioElTitular(dsl, Optional.of(periodoId));
            seguimientos.tocar(dsl, periodoId);
            return queToca(dsl, periodoId);
        });
        // Fuera de la transaccion: la copia local del turno conserva a quien se retiro. Si grupos no responde, se
        // reintenta.
        if (toca.isEmpty() || !sigueSiendoSuyo(toca.get().de())) {
            return false;
        }
        // Se vuelve a mirar en la transaccion que publica: si la cuenta se cargo recien, no sale.
        return enTransaccion(correlacion, dsl -> queToca(dsl, periodoId)
                .filter(a -> a.de().participanteId().equals(toca.get().de().participanteId()))
                .map(a -> publicar(dsl, a, correlacion))
                .orElse(false));
    }

    private Optional<Aviso> queToca(org.jooq.DSLContext dsl, UUID periodoId) {
        return seguimientos
                .tomar(dsl, periodoId)
                .filter(s -> !desembolsos.pagoYaPedido(dsl, periodoId))
                .flatMap(s -> {
                    var cuenta = CuentaParaCobrar.de(
                            seguimientos.cuentas(dsl, s.usuarioId(), s.moneda()),
                            reloj.ahora().atOffset(ZoneOffset.UTC));
                    return cuenta.momento(s.enviados(), s.pozoListo(), s.vence(), reloj.hoy(), plazos)
                            .map(m -> new Aviso(s, cuenta, m));
                });
    }

    private boolean sigueSiendoSuyo(Seguimiento s) {
        return titulares
                .delTurno(s.turnoId())
                .flatMap(TitularDelTurno.Respuesta::participanteId)
                .filter(s.participanteId()::equals)
                .isPresent();
    }

    private boolean publicar(org.jooq.DSLContext dsl, Aviso a, UUID correlacion) {
        outbox.emitir(
                dsl,
                new EventoDominio(
                        TIPO,
                        "periodo",
                        a.de().periodoId(),
                        Map.of(
                                "periodoId", a.de().periodoId().toString(),
                                "grupoId", a.de().grupoId().toString(),
                                "usuarioId", a.de().usuarioId().toString(),
                                "momento", a.momento().name(),
                                "causa", a.cuenta().causa().name(),
                                "saleDesde",
                                        a.cuenta()
                                                .saleDesde()
                                                .map(d -> d.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME))
                                                .orElse("")),
                        correlacion));
        seguimientos.anotar(dsl, a.de().periodoId(), a.de().participanteId(), a.momento(), reloj.hoy());
        return true;
    }

    private <T> T enTransaccion(UUID correlacion, java.util.function.Function<org.jooq.DSLContext, T> paso) {
        ContextoSesion ctx = ContextoSesion.deSistema(PROCESO, new Traza(correlacion.toString()));
        return transaccion.execute(t -> datos.conContexto(ctx, paso::apply));
    }
}
