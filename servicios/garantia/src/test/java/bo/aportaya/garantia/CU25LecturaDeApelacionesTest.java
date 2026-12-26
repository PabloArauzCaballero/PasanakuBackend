package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.ApelacionDelDescargo.EntradaApelacion;
import bo.aportaya.garantia.aplicacion.ApelacionDelDescargo.EntradaResolucionDeApelacion;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDeclaracion;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDescargo;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaResolucion;
import bo.aportaya.garantia.aplicacion.ConsultarExpediente;
import bo.aportaya.garantia.aplicacion.UnaApelacion;
import bo.aportaya.garantia.aplicacion.UnaApelacion.Impedimento;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.garantia.infraestructura.ExpedientesSinConstancia;
import bo.aportaya.garantia.infraestructura.LecturaDeExpedientes;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.time.Duration;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H3.S6.M2 · lo que Cumplimiento lee para resolver una apelacion (garantia 5.3.0), contra Postgres real y con el rol del
 * servicio ({@code svc_garantia}): la cola, el alegato en el expediente y a quien le toca.
 */
class CU25LecturaDeApelacionesTest extends BaseDeGarantia {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private ConsultarExpediente lectura() {
        return new ConsultarExpediente(
                new Datos(dsl),
                new ExpedienteRepositorio(),
                new LecturaDeExpedientes(),
                new ExpedientesSinConstancia(),
                Reloj.delSistema(),
                5,
                SIN_FERIADOS);
    }

    private record Caso(UUID imputado, UUID expedienteId, ContextoSesion quienRechazo) {}

    private static ContextoSesion con(UUID usuario, String rol) {
        return ContextoSesion.de(usuario, rol, new Traza(UUID.randomUUID().toString()));
    }

    private ContextoSesion operador() {
        return con(fixtura.usuario(), "BACKOFFICE");
    }

    private Caso rechazado() {
        RELOJ.desplazar(Duration.ZERO);
        UUID imputado = fixtura.usuario();
        var escenario = fixtura.escenario(imputado);
        ContextoSesion quienRechazo = operador();
        var expediente = transaccion.execute(t -> expedienteCU.declarar(
                new EntradaDeclaracion(
                        "EXP-" + UUID.randomUUID().toString().substring(0, 8),
                        imputado,
                        escenario.participanteId(),
                        escenario.grupoId(),
                        escenario.periodoId(),
                        escenario.cupoId(),
                        escenario.obligacionId(),
                        "APORTE_IMPAGO",
                        "GRAVE",
                        "AUTOMATICO_VENCIMIENTO",
                        Dinero.de("300.00", Moneda.BOB),
                        30,
                        true,
                        "LOG_SISTEMA",
                        "Vencido y sin pago",
                        null,
                        null),
                ComoElServicio.operador(quienRechazo)));
        transaccion.execute(t -> expedienteCU.presentarDescargo(
                new EntradaDescargo(expediente.expedienteId(), "Pague por otro medio", "[]"), contextoDe(imputado)));
        transaccion.execute(t -> expedienteCU.resolverDescargo(
                new EntradaResolucion(expediente.expedienteId(), false, "El comprobante no coincide"),
                ComoElServicio.operador(quienRechazo)));
        return new Caso(imputado, expediente.expedienteId(), quienRechazo);
    }

    private Caso apelado(String argumento) {
        Caso c = rechazado();
        transaccion.execute(
                t -> apelacionCU.apelar(new EntradaApelacion(c.expedienteId(), argumento), contextoDe(c.imputado())));
        return c;
    }

    private void resolver(Caso c, boolean aceptada, String motivo) {
        transaccion.execute(t -> apelacionCU.resolver(
                new EntradaResolucionDeApelacion(c.expedienteId(), aceptada, motivo),
                ComoElServicio.operador(contextoDe(fixtura.usuario()))));
    }

    private <T> T comoServicio(Supplier<T> lectura) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_garantia");
            return lectura.get();
        });
    }

    private ConsultarExpediente.PaginaDeApelaciones cola(ContextoSesion ctx) {
        return comoServicio(() -> lectura().apelaciones(1, 100, ctx, "10.0.0.25"));
    }

    private UnaApelacion enLaCola(Caso c, ContextoSesion ctx) {
        return cola(ctx).items().stream()
                .filter(a -> a.expedienteId().equals(c.expedienteId()))
                .findFirst()
                .orElseThrow();
    }

    @Test
    @DisplayName("rls: la cola trae las apelaciones sin resolver, la mas antigua primero, y pagina sin repetir")
    void colaDeApelaciones() {
        Caso a = apelado("Primera");
        Caso b = apelado("Segunda");
        Caso resuelta = apelado("Ya vista");
        resolver(resuelta, false, "Sin prueba nueva");
        Caso sinApelar = rechazado();
        ContextoSesion quien = operador();

        var todas = cola(quien);
        var ids = todas.items().stream().map(UnaApelacion::expedienteId).toList();

        assertThat(ids).contains(a.expedienteId(), b.expedienteId());
        assertThat(ids).doesNotContain(resuelta.expedienteId(), sinApelar.expedienteId());
        assertThat(ids.indexOf(a.expedienteId())).isLessThan(ids.indexOf(b.expedienteId()));
        assertThat(todas.total()).isEqualTo(ids.size());

        var primera = comoServicio(() -> lectura().apelaciones(1, 1, quien, "10.0.0.25"));
        var segunda = comoServicio(() -> lectura().apelaciones(2, 1, quien, "10.0.0.25"));
        assertThat(primera.items().get(0).expedienteId()).isEqualTo(ids.get(0));
        assertThat(segunda.items().get(0).expedienteId()).isEqualTo(ids.get(1));
        assertThat(primera.total()).isEqualTo(todas.total());
    }

    @Test
    @DisplayName("rls: quien rechazo el descargo y el imputado la ven con su impedimento; otra persona, sin ninguno")
    void diceAQuienLeToca() {
        Caso c = apelado("Hay un error");

        assertThat(enLaCola(c, operador()).impedimento()).isEmpty();
        assertThat(enLaCola(c, c.quienRechazo()).impedimento()).contains(Impedimento.RESOLVIO_EL_DESCARGO);
        assertThat(enLaCola(c, con(c.imputado(), "BACKOFFICE")).impedimento()).contains(Impedimento.ES_EL_IMPUTADO);
        assertThat(comoServicio(() -> lectura().expediente(c.expedienteId(), c.quienRechazo(), "10.0.0.25"))
                        .apelacion()
                        .orElseThrow()
                        .impedimento())
                .contains(Impedimento.RESOLVIO_EL_DESCARGO);
    }

    @Test
    @DisplayName("rls: el expediente trae lo que alego y su plazo; resuelta, trae el motivo; sin apelar, nada")
    void elExpedienteTraeLaApelacion() {
        Caso c = apelado("El banco demoro el abono");
        var abierta = comoServicio(() -> lectura().expediente(c.expedienteId(), operador(), "10.0.0.25"))
                .apelacion()
                .orElseThrow();
        assertThat(abierta.argumento()).isEqualTo("El banco demoro el abono");
        assertThat(abierta.estado()).isEqualTo("PRESENTADA");
        assertThat(abierta.resolverAntesDe()).isAfter(abierta.presentadaEn());
        assertThat(abierta.resolucion()).isNull();

        resolver(c, true, "El extracto lo confirma");
        var resuelta = comoServicio(() -> lectura().expediente(c.expedienteId(), operador(), "10.0.0.25"))
                .apelacion()
                .orElseThrow();
        assertThat(resuelta.estado()).isEqualTo("ACEPTADA");
        assertThat(resuelta.resolucion()).isEqualTo("El extracto lo confirma");
        assertThat(resuelta.resueltaEn()).isNotNull();

        Caso sinApelar = rechazado();
        assertThat(comoServicio(() -> lectura().expediente(sinApelar.expedienteId(), operador(), "10.0.0.25"))
                        .apelacion())
                .isEmpty();
    }

    @Test
    @DisplayName(
            "rls: D9 · leer la cola deja una fila a nombre del imputado, con origen y sin el alegato; sin origen no se lee")
    void dejaRastro() {
        Caso c = apelado("Alegato que no va al rastro");
        ContextoSesion quien = operador();
        cola(quien);

        String filas = (String) dslFixtura.fetchValue(
                """
SELECT string_agg(row_to_json(r)::text, ' ') FROM comun.registro_acceso_datos r
WHERE usuario_consultor_id = ? AND usuario_afectado_id = ?
""",
                quien.usuarioId(),
                c.imputado());
        assertThat(filas).contains("10.0.0.25").contains("cola de apelaciones").doesNotContain("Alegato");

        assertThatThrownBy(() -> comoServicio(() -> lectura().apelaciones(1, 100, operador(), null)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("rechaza · con el rol real, el organizador no ve ninguna apelacion ajena, ni en el total")
    void elOrganizadorNoVeLaCola() {
        apelado("Ajena");

        var visto = cola(con(fixtura.usuario(), "ORGANIZADOR"));

        assertThat(visto.items()).isEmpty();
        assertThat(visto.total()).isZero();
    }
}
