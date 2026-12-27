package bo.aportaya.aportes;

import bo.aportaya.aportes.FixturaDeAportes.Obligacion;
import bo.aportaya.aportes.aplicacion.CU21CobrarAporte;
import bo.aportaya.aportes.aplicacion.CU21CompensarAporte;
import bo.aportaya.aportes.aplicacion.CU21ConfirmarAporte;
import bo.aportaya.aportes.aplicacion.CU21PagarConSaldo;
import bo.aportaya.aportes.aplicacion.DatosAjenosDelPagoAutomatico;
import bo.aportaya.aportes.aplicacion.DevolucionDeUnPago;
import bo.aportaya.aportes.aplicacion.HechosDeGrupos;
import bo.aportaya.aportes.aplicacion.MoraDeCuotasVencidas;
import bo.aportaya.aportes.aplicacion.PagoAutomaticoAlVencer;
import bo.aportaya.aportes.aplicacion.PagoAutomaticoAlVencer.Resultado;
import bo.aportaya.aportes.dominio.PasarelaDePagos;
import bo.aportaya.aportes.infraestructura.AuditoriaRepositorio;
import bo.aportaya.aportes.infraestructura.CorridaPagoAutomaticoRepositorio;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.PagoAutomaticoRepositorio;
import bo.aportaya.aportes.infraestructura.PagoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.AfterEach;

/**
 * El pago automatico contra PostgreSQL real, con el rol del servicio. {@code grupos} es un DOBLE declarado (regla 65) y se
 * controla que contesta {@code nucleo-financiero}: aca nada se da por pagado sin su respuesta.
 */
abstract class BaseDePagoAutomatico extends BaseDeAportes {

    /** De quien es hoy cada participacion; {@code mudo}: no contesta. */
    protected static final class Grupos implements DatosAjenosDelPagoAutomatico {
        final Map<UUID, UUID> titularDe = new ConcurrentHashMap<>();
        boolean abierto = true;
        boolean mudo;
        boolean explota;
        /** Contesta que ahi no hay a quien cobrarle: se retiro o fue removido. */
        boolean nadie;
        /** Lo que pasa entre que se eligio la cuota y se cobra. */
        Runnable mientras = () -> {};

        @Override
        public boolean conectado() {
            return true;
        }

        @Override
        public Optional<Titular> titular(UUID participanteId, UUID periodoId) {
            mientras.run();
            if (explota) {
                throw new IllegalStateException("timeout");
            }
            if (nadie) {
                return Optional.of(Titular.NADIE);
            }
            return mudo
                    ? Optional.empty()
                    : Optional.ofNullable(titularDe.get(participanteId))
                            .map(u -> new Titular(u, abierto, Optional.of(new HechosDeGrupos.Rotulo("Grupo", 3))));
        }
    }

    protected final Grupos grupos = new Grupos();
    protected Reloj reloj = Reloj.delSistema();

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private static final PasarelaDePagos SIN_ORDEN = new PasarelaDePagos() {
        @Override
        public OrdenDeCobro crearOrdenDeCobro(SolicitudDeCobro solicitud) {
            throw new AssertionError("no debia abrir una orden");
        }

        @Override
        public Optional<CobroConsultado> consultarEstado(String referenciaProveedor) {
            throw new AssertionError("no debia consultar");
        }
    };

    private static MoraDeCuotasVencidas mora() {
        return BaseDeCalendario.mora(Reloj.delSistema());
    }

    /** A quien se le pregunta por la participacion. */
    protected DatosAjenosDelPagoAutomatico ajenos() {
        return grupos;
    }

    protected Resultado correr() {
        return automatico().correr(sistema(), () -> {});
    }

    protected PagoAutomaticoAlVencer automatico() {
        return new PagoAutomaticoAlVencer(
                new Datos(dsl),
                new PagoAutomaticoRepositorio(),
                new CorridaPagoAutomaticoRepositorio(),
                conSaldo(),
                ajenos(),
                reloj,
                transaccion.getTransactionManager());
    }

    private CU21PagarConSaldo conSaldo() {
        var datos = new Datos(dsl);
        var obligaciones = new ObligacionRepositorio();
        var pagos = new PagoRepositorio();
        var pedido =
                new CU21CobrarAporte(datos, obligaciones, pagos, new Outbox("aportes"), mora(), Reloj.delSistema());
        return new CU21PagarConSaldo(datos, obligaciones, pagos, pedido, SIN_ORDEN);
    }

    protected void pagarAMano(Obligacion o, UUID persona) {
        transaccion.executeWithoutResult(t -> conSaldo()
                .pagarConSaldo(UUID.randomUUID().toString(), o.id(), Optional.empty(), true, contextoDe(persona)));
    }

    protected void enElDia(int dia) {
        reloj = Reloj.fijo(Instant.now().plus(Duration.ofDays(dia)));
    }

    /** La gracia de la cuota termina {@code dias} despues de su vencimiento. */
    protected void conGraciaDe(UUID obligacion, int dias) {
        dslFixtura.execute(
                "UPDATE aportes.obligacion_aporte SET fecha_fin_gracia = fecha_vencimiento + ? WHERE id = ?",
                dias,
                obligacion);
    }

    /** {@code automatico/avisar} de cada rechazo de esa cuota, en orden. */
    protected List<String> avisos(UUID obligacion) {
        return dslFixtura
                .fetch(
                        """
                        SELECT (payload->>'automatico') || '/' || (payload->>'avisar') FROM aportes.evento_dominio
                         WHERE tipo = 'aportes.aporte_compensado' AND agregado_id = ? ORDER BY ocurrido_en
                        """,
                        obligacion)
                .getValues(0, String.class);
    }

    protected static ContextoSesion sistema() {
        return ContextoSesion.deSistema(
                UUID.fromString("00000000-0000-4000-8000-000000000031"),
                new Traza(UUID.randomUUID().toString()));
    }

    /** Una cuota de Bs 100 con el pago automatico encendido por su titular. */
    protected Obligacion encendida(UUID persona, int dias) {
        var o = fixtura.obligacion(persona, "100.00", dias);
        fijar(o.participanteId(), true, persona);
        grupos.titularDe.put(o.participanteId(), persona);
        return o;
    }

    protected void fijar(UUID participante, boolean activo, UUID persona) {
        transaccion.executeWithoutResult(
                t -> new PagoAutomaticoRepositorio().fijar(dsl, participante, activo, persona));
    }

    protected int pagos(UUID obligacion) {
        return contar("SELECT count(*)::int FROM aportes.pago WHERE obligacion_id = ?", obligacion);
    }

    protected String cuota(UUID obligacion) {
        return dslFixtura
                .fetchOne("SELECT estado FROM aportes.obligacion_aporte WHERE id = ?", obligacion)
                .get(0, String.class);
    }

    protected org.jooq.Record pedidoDeDebito(UUID obligacion) {
        return dslFixtura.fetchOne(
                """
                SELECT payload->>'pagoId' AS pago, payload->>'usuarioId' AS persona, payload->>'monto' AS monto,
                       payload->>'canal' AS canal, payload->>'grupoNombre' AS grupo
                  FROM aportes.evento_dominio WHERE tipo = 'aportes.aporte_cobrado' AND agregado_id = ?
                """,
                obligacion);
    }

    /** Lo que contesta nucleo-financiero. */
    protected void debito(UUID obligacion, UUID pago, boolean alcanza) {
        var datos = new Datos(dsl);
        if (alcanza) {
            transaccion.executeWithoutResult(t -> CobroConDebitoInmediato.confirmacion(
                            datos,
                            new ObligacionRepositorio(),
                            new PagoRepositorio(),
                            new Outbox("aportes"),
                            mora(),
                            Reloj.delSistema())
                    .procesar(new CU21ConfirmarAporte.AporteAplicado(
                            UUID.randomUUID(), UUID.randomUUID(), pago, obligacion)));
            return;
        }
        transaccion.executeWithoutResult(t -> new CU21CompensarAporte(
                        datos,
                        new PagoRepositorio(),
                        new ObligacionRepositorio(),
                        consumidos,
                        new Outbox("aportes"),
                        new AuditoriaRepositorio(),
                        new DevolucionDeUnPago(new ObligacionRepositorio(), mora()),
                        reloj)
                .procesar(new CU21CompensarAporte.AporteNoAplicado(
                        UUID.randomUUID(), UUID.randomUUID(), pago, obligacion, "SALDO_INSUFICIENTE")));
    }

    protected UUID elPago(UUID obligacion) {
        return dslFixtura
                .fetchOne(
                        "SELECT id FROM aportes.pago WHERE obligacion_id = ? ORDER BY fecha_hora_pago DESC LIMIT 1",
                        obligacion)
                .get(0, UUID.class);
    }
}
