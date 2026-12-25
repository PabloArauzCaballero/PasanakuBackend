package bo.aportaya.notificaciones;

import static bo.aportaya.notificaciones.dominio.AccesoDeLaCuenta.COMPLETO;
import static bo.aportaya.notificaciones.dominio.AccesoDeLaCuenta.NINGUNO;
import static bo.aportaya.notificaciones.dominio.AccesoDeLaCuenta.RESTRINGIDO;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Debido proceso con la cuenta restringida: guardar el aviso en una bandeja que no puede abrir no prueba que se entero. */
class AvisosDeCuentaRestringidaRepositorioTest extends BaseDeMovimientos {

    /** Miercoles 11 de noviembre de 2026, 15:00 en La Paz. */
    private static final Instant MIERCOLES = Instant.parse("2026-11-11T19:00:00Z");

    private Instant hora = MIERCOLES;
    private AvisosDelExpediente avisos;
    private AnotarCuentaRestringida cuentas;
    private RespaldoAlResolver alResolver;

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

    private Resultado declarado(UUID expediente, UUID persona) {
        return declarado(expediente, persona, "");
    }

    private Resultado recuperado(UUID expediente, UUID persona, Instant desde) {
        return declarado(
                expediente, persona, ",\"motivoDelAviso\":\"ACCESO_RECUPERADO\",\"accesoDesde\":\"" + desde + "\"");
    }

    private Resultado declarado(UUID expediente, UUID persona, String ademas) {
        var n = MovimientosDeEnsayo.leerExpediente(
                "garantia.incumplimiento_declarado",
                UUID.randomUUID(),
                UUID.randomUUID(),
                MIERCOLES,
                "{\"expedienteId\":\"%s\",\"codigoExpediente\":\"EXP-1\",\"usuarioId\":\"%s\",\"tipo\":\"APORTE_IMPAGO\",\"monto\":\"500.00\",\"moneda\":\"BOB\",\"diasHabilesDeDescargo\":\"5\"%s}"
                        .formatted(expediente, persona, ademas));
        return comoServicio(() -> avisos.avisar(n, sistema()));
    }

    private boolean restringir(UUID persona, AccesoDeLaCuenta acceso, Instant desde) {
        return comoServicio(() -> cuentas.anotar(persona, acceso, desde, sistema()));
    }

    /** El proveedor acepta lo que esa persona tiene en la cola: lo mismo que hace CU-83 al marcar el envio. */
    private void aceptaElPush(UUID persona) {
        var envio = dslFixtura.fetchOne(
                """
                SELECT c.id, e.id, e.destinatario, e.clave_idempotencia FROM notificaciones.cola_envio c
                  JOIN notificaciones.envio_notificacion e ON e.id = c.envio_id
                  JOIN notificaciones.notificacion n ON n.id = e.notificacion_id
                 WHERE n.usuario_id = ? AND e.canal = 'PUSH' AND e.enviado_en IS NULL
                """,
                persona);
        var item = new EnCola(
                envio.get(0, UUID.class),
                envio.get(1, UUID.class),
                (short) 1,
                Canal.PUSH,
                envio.get(2, String.class),
                (short) 3,
                envio.get(3, String.class));
        comoServicio(() -> new Datos(dsl).conContexto(sistema(), d -> {
            var envios = new EnvioRepositorio();
            envios.marcarEnviado(d, item.envioId(), "mensaje-1", hora.atOffset(ZoneOffset.UTC));
            envios.sacarDeLaCola(d, item.colaId());
            alResolver.entregado(d, item, sistema());
            return null;
        }));
    }

    private List<String> constancias(UUID expediente) {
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

    @Test
    @DisplayName(
            "restringida: guardar en la bandeja no deja constancia; sale al aceptarse el push y el plazo es desde ahi")
    void saleAlAceptarse() {
        UUID persona = personaConTelefono();
        UUID expediente = UUID.randomUUID();
        restringir(persona, RESTRINGIDO, MIERCOLES.minusSeconds(60));

        assertThat(declarado(expediente, persona)).isEqualTo(Resultado.AVISADO_SIN_CONSTANCIA);
        assertThat(bandeja(persona)).hasSize(1);
        assertThat(constancias(expediente)).isEmpty();

        hora = MIERCOLES.plus(Duration.ofDays(1));
        aceptaElPush(persona);
        // Aceptado el jueves 12: cinco dias habiles, hasta el jueves 19 a las 23:59:59.
        String esperada = "DESCARGO_HABILITADO 2026-11-12T19:00:00Z 2026-11-20T03:59:59Z";
        assertThat(constancias(expediente)).containsExactly(esperada);

        // garantia lo publica de nuevo: a la persona ya le llego y sigue en fecha. Se repite la misma constancia.
        hora = hora.plus(Duration.ofDays(1));
        assertThat(declarado(expediente, persona)).isEqualTo(Resultado.YA_AVISADO);
        assertThat(bandeja(persona)).hasSize(1);
        assertThat(constancias(expediente)).containsExactly(esperada, esperada);
    }

    @Test
    @DisplayName("restringida y sin correo ni telefono: nunca hay constancia, y pedirlo de nuevo no la inventa")
    void nadaLeLlega() {
        UUID persona = fixtura.usuario();
        UUID expediente = UUID.randomUUID();
        restringir(persona, RESTRINGIDO, MIERCOLES.minusSeconds(60));

        declarado(expediente, persona);
        hora = MIERCOLES.plus(Duration.ofDays(1));
        assertThat(declarado(expediente, persona)).isEqualTo(Resultado.AVISADO_SIN_CONSTANCIA);

        assertThat(constancias(expediente)).isEmpty();
    }

    @Test
    @DisplayName(
            "bloqueada por seguridad: ningun aviso con plazo ni constancia; al recuperar el acceso, aviso nuevo y plazo entero")
    void bloqueada() {
        UUID persona = personaConTelefono();
        UUID expediente = UUID.randomUUID();
        restringir(persona, NINGUNO, MIERCOLES.minusSeconds(60));

        assertThat(declarado(expediente, persona)).isEqualTo(Resultado.SIN_ACCESO);
        assertThat(bandeja(persona)).isEmpty();
        assertThat(enviosPorPush(persona)).isZero();

        // El pedido de garantia llega antes que el cambio de identidad: falla para que Kafka lo repita, y despues sale.
        hora = MIERCOLES.plus(Duration.ofDays(1));
        assertThatThrownBy(() -> recuperado(expediente, persona, hora)).isInstanceOf(IllegalStateException.class);
        assertThat(bandeja(persona)).isEmpty();
        restringir(persona, COMPLETO, hora);
        assertThat(recuperado(expediente, persona, hora)).isEqualTo(Resultado.AVISADO);
        assertThat(bandeja(persona)).hasSize(1);
        assertThat(constancias(expediente))
                .containsExactly("DESCARGO_HABILITADO 2026-11-12T19:00:00Z 2026-11-20T03:59:59Z");
    }

    @Test
    @DisplayName("la vuelven a bloquear antes de que llegue el pedido de avisarle: no se le avisa ningun plazo")
    void bloqueadaOtraVez() {
        UUID persona = fixtura.usuario();
        UUID expediente = UUID.randomUUID();
        restringir(persona, COMPLETO, MIERCOLES);
        restringir(persona, NINGUNO, MIERCOLES.plusSeconds(60));

        assertThat(recuperado(expediente, persona, MIERCOLES)).isEqualTo(Resultado.SIN_ACCESO);
        assertThat(constancias(expediente)).isEmpty();
    }

    @Test
    @DisplayName("se bloquea con el aviso en camino: aunque el proveedor lo acepte no hay constancia")
    void bloqueadaConElAvisoEnCamino() {
        UUID persona = personaConTelefono();
        UUID expediente = UUID.randomUUID();
        restringir(persona, RESTRINGIDO, MIERCOLES.minusSeconds(60));
        declarado(expediente, persona);

        restringir(persona, NINGUNO, MIERCOLES);
        aceptaElPush(persona);

        assertThat(constancias(expediente)).isEmpty();
    }

    @Test
    @DisplayName("se bloquea con el plazo corriendo: al volver hay aviso nuevo aunque la fecha anterior siga vigente")
    void recuperaConLaFechaVigente() {
        UUID persona = fixtura.usuario();
        UUID expediente = UUID.randomUUID();
        assertThat(declarado(expediente, persona)).isEqualTo(Resultado.AVISADO);

        restringir(persona, NINGUNO, MIERCOLES.plusSeconds(60));
        hora = MIERCOLES.plus(Duration.ofDays(1));
        restringir(persona, COMPLETO, hora);
        assertThat(recuperado(expediente, persona, hora)).isEqualTo(Resultado.AVISADO);

        assertThat(bandeja(persona)).hasSize(2);
        assertThat(constancias(expediente)).hasSize(2).last().asString().endsWith("2026-11-20T03:59:59Z");
    }

    @Test
    @DisplayName("sin restriccion la constancia sale al guardar, y aceptar el push no la repite")
    void sinRestriccion() {
        UUID persona = personaConTelefono();
        UUID expediente = UUID.randomUUID();

        assertThat(declarado(expediente, persona)).isEqualTo(Resultado.AVISADO);
        aceptaElPush(persona);

        assertThat(constancias(expediente)).hasSize(1);
    }

    @Test
    @DisplayName("limite: gana lo mas nuevo; un evento repetido o atrasado no cambia nada")
    void ganaLoMasNuevo() {
        UUID persona = fixtura.usuario();
        assertThat(restringir(persona, RESTRINGIDO, MIERCOLES)).isTrue();
        assertThat(restringir(persona, RESTRINGIDO, MIERCOLES)).isFalse();
        assertThat(restringir(persona, COMPLETO, MIERCOLES.plusSeconds(10))).isTrue();
        assertThat(restringir(persona, RESTRINGIDO, MIERCOLES.plusSeconds(5))).isFalse();

        UUID expediente = UUID.randomUUID();
        assertThat(declarado(expediente, persona)).isEqualTo(Resultado.AVISADO);
    }
}
