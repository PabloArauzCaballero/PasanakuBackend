package bo.aportaya.notificaciones;

import bo.aportaya.notificaciones.aplicacion.AnotarCuentaRestringida;
import bo.aportaya.notificaciones.aplicacion.AvisosDelExpediente;
import bo.aportaya.notificaciones.aplicacion.AvisosDelExpediente.Resultado;
import bo.aportaya.notificaciones.aplicacion.CU80DespacharNotificacion;
import bo.aportaya.notificaciones.aplicacion.CU83DespacharLote.RespaldoAlResolver;
import bo.aportaya.notificaciones.aplicacion.ConstanciaAlLlegarPorFuera;
import bo.aportaya.notificaciones.aplicacion.RespaldoDeCanales;
import bo.aportaya.notificaciones.consumo.MovimientosDeEnsayo;
import bo.aportaya.notificaciones.dominio.AccesoDeLaCuenta;
import bo.aportaya.notificaciones.dominio.Canal;
import bo.aportaya.notificaciones.dominio.VentanaDeEnvio;
import bo.aportaya.notificaciones.infraestructura.BandejaAlAlcanceRepositorio;
import bo.aportaya.notificaciones.infraestructura.EnvioRepositorio;
import bo.aportaya.notificaciones.infraestructura.EnvioRepositorio.EnCola;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.notificaciones.infraestructura.SupresionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CalendarioHabil;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;

/** Los avisos del expediente con el rol real, la hora fija y la cuenta que se restringe o se recupera. */
abstract class BaseDeCuentaRestringida extends BaseDeMovimientos {

    /** Miercoles 11 de noviembre de 2026, 15:00 en La Paz. */
    protected static final Instant MIERCOLES = Instant.parse("2026-11-11T19:00:00Z");

    protected Instant hora = MIERCOLES;
    protected AvisosDelExpediente avisos;
    protected AnotarCuentaRestringida cuentas;
    protected RespaldoAlResolver alResolver;

    @BeforeEach
    void armarExpedientes() {
        Datos datos = new Datos(dsl);
        var notificaciones = new NotificacionRepositorio();
        var bandeja = new BandejaAlAlcanceRepositorio();
        CalendarioHabil finDeSemana = d -> d.getDayOfWeek().getValue() > 5;
        Reloj reloj = () -> hora;
        var cu80 = new CU80DespacharNotificacion(
                datos,
                notificaciones,
                new SupresionRepositorio(),
                despachoDeAviso,
                reloj,
                new VentanaDeEnvio(LocalTime.of(8, 0), LocalTime.of(20, 0)));
        var outbox = new Outbox("notificaciones");
        avisos = new AvisosDelExpediente(
                datos, notificaciones, cu80, bandeja, finDeSemana, outbox, reloj, "notificaciones");
        cuentas = new AnotarCuentaRestringida(datos, bandeja);
        alResolver = new ConstanciaAlLlegarPorFuera(
                new RespaldoDeCanales(notificaciones, cu80, reloj), bandeja, finDeSemana, outbox, reloj);
        proveedorDePush();
    }

    protected Resultado declarado(UUID expediente, UUID persona) {
        return declarado(expediente, persona, "");
    }

    protected Resultado recuperado(UUID expediente, UUID persona, Instant desde) {
        return declarado(
                expediente, persona, ",\"motivoDelAviso\":\"ACCESO_RECUPERADO\",\"accesoDesde\":\"" + desde + "\"");
    }

    protected Resultado declarado(UUID expediente, UUID persona, String ademas) {
        var n = MovimientosDeEnsayo.leerExpediente(
                "garantia.incumplimiento_declarado",
                UUID.randomUUID(),
                UUID.randomUUID(),
                MIERCOLES,
                "{\"expedienteId\":\"%s\",\"codigoExpediente\":\"EXP-1\",\"usuarioId\":\"%s\",\"tipo\":\"APORTE_IMPAGO\",\"monto\":\"500.00\",\"moneda\":\"BOB\",\"diasHabilesDeDescargo\":\"5\"%s}"
                        .formatted(expediente, persona, ademas));
        return comoServicio(() -> avisos.avisar(n, sistema()));
    }

    protected boolean restringir(UUID persona, AccesoDeLaCuenta acceso, Instant desde) {
        return comoServicio(() -> cuentas.anotar(persona, acceso, desde, sistema()));
    }

    /** El proveedor acepta lo que esa persona tiene en la cola: lo mismo que hace CU-83 al marcar el envio. */
    protected void aceptaElPush(UUID persona) {
        loAcepta(persona, Canal.PUSH);
    }

    /** El proveedor acepta lo que esa persona tiene en la cola por {@code canal}. */
    protected void loAcepta(UUID persona, Canal canal) {
        var envio = dslFixtura.fetchOne(
                """
                SELECT c.id, e.id, e.destinatario, e.clave_idempotencia FROM notificaciones.cola_envio c
                  JOIN notificaciones.envio_notificacion e ON e.id = c.envio_id
                  JOIN notificaciones.notificacion n ON n.id = e.notificacion_id
                 WHERE n.usuario_id = ? AND e.canal = ? AND e.enviado_en IS NULL
                """,
                persona,
                canal.name());
        var item = new EnCola(
                envio.get(0, UUID.class),
                envio.get(1, UUID.class),
                (short) 1,
                canal,
                envio.get(2, String.class),
                (short) 3,
                envio.get(3, String.class));
        comoServicio(() -> new Datos(dsl).conContexto(sistema(), d -> {
            var envios = new EnvioRepositorio();
            envios.marcarEnviado(d, item.envioId(), "mensaje-" + item.envioId(), hora.atOffset(ZoneOffset.UTC));
            envios.sacarDeLaCola(d, item.colaId());
            alResolver.entregado(d, item, sistema());
            return null;
        }));
    }

    protected List<String> constancias(UUID expediente) {
        return dslFixtura
                .fetch(
                        """
                        SELECT (payload->>'tipo') || ' ' || (payload->>'guardadoEn') || ' ' || (payload->>'fechaLimite')
                          FROM notificaciones.evento_dominio
                         WHERE tipo = 'notificaciones.aviso_guardado' AND agregado_id = ? ORDER BY ocurrido_en
                        """,
                        expediente)
                .getValues(0, String.class);
    }
}
