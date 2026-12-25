package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.garantia.aplicacion.AvisarDeNuevo;
import bo.aportaya.garantia.aplicacion.ConsultarExpediente;
import bo.aportaya.garantia.dominio.AvisoGuardado.Tipo;
import bo.aportaya.garantia.dominio.Firmeza.Situacion;
import bo.aportaya.garantia.infraestructura.ApelacionRepositorio;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.garantia.infraestructura.ExpedientesSinConstancia;
import bo.aportaya.garantia.infraestructura.LecturaDeExpedientes;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 66 · los expedientes sin constancia: se vuelve a avisar una vez, y los ya vencidos los mira una persona. */
class CU25AvisarDeNuevoTest extends BaseDeExpediente {

    private static final Duration UN_RATO = Duration.ofHours(7);

    private AvisarDeNuevo.Vuelta vuelta(Duration despues) {
        RelojAjustable reloj = new RelojAjustable();
        reloj.desplazar(despues);
        return new AvisarDeNuevo(
                        new Datos(dsl),
                        transaccion,
                        new ExpedientesSinConstancia(),
                        new ExpedienteRepositorio(),
                        new ApelacionRepositorio(),
                        firmeza,
                        new Outbox("garantia"),
                        reloj,
                        5,
                        5,
                        Duration.ofHours(6),
                        1)
                .correr(ContextoSesion.deSistema(
                        UUID.randomUUID(), new Traza(UUID.randomUUID().toString())));
    }

    private int publicados(Caso c, String tipo) {
        return contar(
                "SELECT count(*)::int FROM garantia.evento_dominio WHERE tipo = ? AND payload::jsonb->>'expedienteId' = ?",
                tipo,
                c.expedienteId().toString());
    }

    @Test
    @DisplayName(
            "Dado un expediente abierto sin constancia de su aviso · Cuando corre dos veces la tarea que vuelve a avisar · Entonces el hecho se publica una sola vez mas y el plazo corre entero desde la constancia nueva")
    void unaVezCadaUno() {
        Caso sin = sinAviso();
        Caso con = sinAviso();
        registrar(aviso(con, Tipo.DESCARGO_HABILITADO, ahora()));

        vuelta(Duration.ofHours(1));
        assertThat(publicados(sin, "garantia.incumplimiento_declarado"))
                .as("todavia puede llegar")
                .isEqualTo(1);
        vuelta(UN_RATO);
        vuelta(UN_RATO.multipliedBy(2));

        assertThat(publicados(sin, "garantia.incumplimiento_declarado")).isEqualTo(2);
        assertThat(publicados(con, "garantia.incumplimiento_declarado")).isEqualTo(1);
        var repetido = dslFixtura.fetchOne(
                """
                SELECT payload::jsonb->>'usuarioId', payload::jsonb->>'diasHabilesDeDescargo'
                  FROM garantia.evento_dominio
                 WHERE tipo = 'garantia.incumplimiento_declarado' AND payload::jsonb->>'expedienteId' = ?
                 ORDER BY ocurrido_en DESC LIMIT 1
                """,
                sin.expedienteId().toString());
        assertThat(repetido.get(0)).isEqualTo(sin.usuario().toString());
        assertThat(repetido.get(1)).isEqualTo("5");

        registrarA(Duration.ofDays(2), aviso(sin, Tipo.DESCARGO_HABILITADO, ahora().plusDays(2)));
        assertThat(situacion(sin, Duration.ofDays(6))).isEqualTo(Situacion.EN_PLAZO_DE_DESCARGO);
    }

    @Test
    @DisplayName(
            "Dado un descargo rechazado sin constancia de su aviso · Cuando corre la tarea que vuelve a avisar · Entonces se publica de nuevo el rechazo y no la apertura")
    void elRechazo() {
        Caso c = sinAviso();
        rechazarElDescargo(c);

        vuelta(UN_RATO);
        vuelta(UN_RATO);

        assertThat(publicados(c, "garantia.descargo_resuelto")).isEqualTo(2);
        assertThat(publicados(c, "garantia.incumplimiento_declarado")).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un expediente sin constancia que con la cuenta anterior ya habria vencido · Cuando corre la tarea que vuelve a avisar · Entonces no se avisa ni se restringe y aparece en la lista para que lo revise una persona")
    void losVencidos() {
        Caso c = sinAviso();
        restriccionDeAntes(c);
        Duration despues = Duration.ofDays(9);

        assertThat(vuelta(despues).paraRevisar()).isPositive();

        assertThat(publicados(c, "garantia.incumplimiento_declarado")).isEqualTo(1);
        assertThat(situacion(c, despues)).isEqualTo(Situacion.EN_PLAZO_DE_DESCARGO);
        RelojAjustable reloj = new RelojAjustable();
        reloj.desplazar(despues);
        var lectura = new ConsultarExpediente(
                new Datos(dsl),
                new ExpedienteRepositorio(),
                new LecturaDeExpedientes(),
                new ExpedientesSinConstancia(),
                reloj,
                5);
        var pagina =
                transaccion.execute(t -> lectura.sinAviso(1, 100, ComoElServicio.operador(c.gestor()), "203.0.113.9"));
        assertThat(pagina.total()).isEqualTo(pagina.items().size());
        assertThat(pagina.items())
                .filteredOn(x -> x.expedienteId().equals(c.expedienteId()))
                .singleElement()
                .satisfies(x -> {
                    assertThat(x.avisoQueFalta()).isEqualTo("DESCARGO_HABILITADO");
                    assertThat(x.restringida()).isTrue();
                    assertThat(x.vencia()).isBefore(ahora().plus(despues));
                });
        assertThat(contar(
                        "SELECT count(*)::int FROM garantia.lista_restriccion_interna WHERE usuario_id = ?",
                        c.usuario()))
                .isEqualTo(1);
        var ajena = transaccion.execute(t -> lectura.sinAviso(1, 100, c.suyo(), "203.0.113.9"));
        assertThat(ajena.items()).allMatch(x -> x.expedienteId().equals(c.expedienteId()));
    }
}
