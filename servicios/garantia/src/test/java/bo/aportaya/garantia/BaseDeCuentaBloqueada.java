package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.garantia.aplicacion.AvisarDeNuevo;
import bo.aportaya.garantia.aplicacion.ConsultarExpediente;
import bo.aportaya.garantia.aplicacion.RegistrarAvisoGuardado.Resultado;
import bo.aportaya.garantia.aplicacion.RegistrarCambioDeAcceso;
import bo.aportaya.garantia.dominio.AvisoGuardado.Tipo;
import bo.aportaya.garantia.dominio.CambioDeAcceso;
import bo.aportaya.garantia.dominio.CambioDeAcceso.Acceso;
import bo.aportaya.garantia.infraestructura.ApelacionRepositorio;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.garantia.infraestructura.ExpedientesSinConstancia;
import bo.aportaya.garantia.infraestructura.LecturaDeExpedientes;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Los cambios de acceso de una cuenta, con el reloj corrido. Doble del pacto {@code identidad-garantia-cuenta-restringida}. */
abstract class BaseDeCuentaBloqueada extends BaseDeExpediente {

    protected static final Duration UN_MES = Duration.ofDays(30);
    protected static final String RESTRINGIR =
            """
            INSERT INTO garantia.lista_restriccion_interna
                (usuario_id, registro_origen_id, motivo, nivel_restriccion, monto_adeudado, incluido_en)
            VALUES (?, ?, 'Directo', 'LIMITADO', 300.00, ?::timestamptz)
            """;

    protected static RelojAjustable reloj(Duration despues) {
        RelojAjustable reloj = new RelojAjustable();
        reloj.desplazar(despues);
        return reloj;
    }

    protected AvisarDeNuevo avisos(Duration despues) {
        return new AvisarDeNuevo(
                new Datos(dsl),
                transaccion,
                new ExpedientesSinConstancia(),
                new ExpedienteRepositorio(),
                new ApelacionRepositorio(),
                firmeza,
                new Outbox("garantia"),
                reloj(despues),
                SIN_FERIADOS,
                5,
                5,
                Duration.ofHours(6),
                50);
    }

    /** identidad avisa, y garantia lo procesa en ese mismo momento. */
    protected RegistrarCambioDeAcceso.Resultado cambia(Caso c, Acceso acceso, Duration cuando) {
        return llega(c, acceso, cuando, cuando);
    }

    protected RegistrarCambioDeAcceso.Resultado llega(Caso c, Acceso acceso, Duration desde, Duration procesado) {
        return procesar(
                new CambioDeAcceso(UUID.randomUUID(), UUID.randomUUID(), c.usuario(), acceso, ahora().plus(desde)),
                procesado);
    }

    protected RegistrarCambioDeAcceso.Resultado procesar(CambioDeAcceso cambio, Duration cuando) {
        var cu = new RegistrarCambioDeAcceso(
                new Datos(dsl),
                new ExpedienteRepositorio(),
                firmeza,
                avisos(cuando),
                new Outbox("garantia"),
                reloj(cuando));
        return transaccion.execute(t -> cu.registrar(cambio));
    }

    protected int avisosPorVolver(Caso c, String tipo) {
        return contar(
                """
                SELECT count(*)::int FROM garantia.evento_dominio
                 WHERE tipo = ? AND payload::jsonb->>'expedienteId' = ?
                   AND payload::jsonb->>'motivoDelAviso' = 'ACCESO_RECUPERADO'
                   AND payload::jsonb->>'accesoDesde' IS NOT NULL
                """,
                tipo,
                c.expedienteId().toString());
    }

    protected int restriccionesVivas(Caso c) {
        return contar(
                "SELECT count(*)::int FROM garantia.lista_restriccion_interna WHERE registro_origen_id = ? AND retirado_en IS NULL",
                c.expedienteId());
    }

    protected int enElHistorial(Caso c, String motivo) {
        return contar(
                "SELECT count(*)::int FROM garantia.historial_estado_incumplimiento WHERE registro_id = ? AND motivo LIKE ?",
                c.expedienteId(),
                motivo + "%");
    }

    protected Caso conPlazoCorriendo() {
        Caso c = sinAviso();
        assertThat(registrar(aviso(c, Tipo.DESCARGO_HABILITADO, ahora()))).isEqualTo(Resultado.REGISTRADO);
        return c;
    }

    protected static boolean esperar(CountDownLatch senal) {
        try {
            assertThat(senal.await(20, TimeUnit.SECONDS)).isTrue();
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    protected ConsultarExpediente.CasoSinAviso lista(Caso c, Duration despues) {
        var lectura = new ConsultarExpediente(
                new Datos(dsl),
                new ExpedienteRepositorio(),
                new LecturaDeExpedientes(),
                new ExpedientesSinConstancia(),
                reloj(despues),
                5,
                SIN_FERIADOS);
        return transaccion.execute(t -> {
            for (int pagina = 1; ; pagina++) {
                var vista = lectura.sinAviso(pagina, 100, ComoElServicio.operador(c.gestor()), "127.0.0.1");
                for (var x : vista.items()) {
                    if (x.expedienteId().equals(c.expedienteId())) {
                        return x;
                    }
                }
                assertThat(vista.items()).as("esta en alguna pagina").isNotEmpty();
            }
        });
    }
}
