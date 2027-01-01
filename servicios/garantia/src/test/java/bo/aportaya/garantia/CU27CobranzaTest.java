package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDeclaracion;
import bo.aportaya.garantia.aplicacion.CU27RestringirDeudor.EntradaRestriccion;
import bo.aportaya.garantia.aplicacion.ListarRestriccionesDeCobranza;
import bo.aportaya.garantia.infraestructura.GestionRepositorio;
import bo.aportaya.garantia.infraestructura.RestriccionesDeCobranza;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-27 · lo que Cobranza ve y puede levantar desde su pantalla. */
class CU27CobranzaTest extends BaseDeGarantia {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private record Puesta(UUID usuario, UUID restriccionId, ContextoSesion gestor) {}

    private Puesta restringido() {
        UUID usuario = fixtura.usuario();
        var escenario = fixtura.escenario(usuario);
        ContextoSesion gestor = contextoDe(fixtura.usuario());
        UUID fondo = fixtura.fondo(escenario.grupoId(), "50000.00");
        fixtura.aportarAlFondo(fondo, escenario.participanteId(), "50000.00", "50000.00");
        var expediente = transaccion.execute(t -> expedienteCU.declarar(
                new EntradaDeclaracion(
                        "EXP-" + UUID.randomUUID().toString().substring(0, 8),
                        usuario,
                        escenario.participanteId(),
                        escenario.grupoId(),
                        escenario.periodoId(),
                        escenario.cupoId(),
                        escenario.obligacionId(),
                        "APORTE_IMPAGO",
                        "GRAVE",
                        "AUTOMATICO_VENCIMIENTO",
                        Dinero.de("800.00", Moneda.BOB),
                        30,
                        true,
                        "LOG_SISTEMA",
                        "Vencido y sin pago",
                        null,
                        null),
                ComoElServicio.operador(gestor)));
        fixturaDeDeudor.cubiertoPorElFondo(expediente.expedienteId(), "800.00", gestor.usuarioId(), true);
        var salida = transaccion.execute(t -> restriccionCU.restringir(
                new EntradaRestriccion(
                        expediente.expedienteId(), "LIMITADO", "Deuda sin regularizar", Optional.empty()),
                ComoElServicio.operador(gestor)));
        return new Puesta(usuario, salida.restriccionId(), gestor);
    }

    private ListarRestriccionesDeCobranza.Pagina listar(ContextoSesion quien) {
        var listado = new ListarRestriccionesDeCobranza(
                new Datos(dsl), new RestriccionesDeCobranza(), new GestionRepositorio(), RELOJ);
        return transaccion.execute(t -> listado.ejecutar(1, 100, ComoElServicio.operador(quien), "127.0.0.1"));
    }

    private boolean levantar(UUID restriccionId, ContextoSesion quien) {
        return Boolean.TRUE.equals(transaccion.execute(
                t -> restriccionCU.levantar(restriccionId, "Pago verificado", ComoElServicio.operador(quien))));
    }

    private int sinLevantar(UUID restriccionId) {
        return contar(
                "SELECT count(*)::int FROM garantia.lista_restriccion_interna WHERE id = ? AND retirado_en IS NULL",
                restriccionId);
    }

    @Test
    @DisplayName(
            "Dada una restricción vigente por una deuda · Cuando Cobranza la levanta con un motivo · Entonces queda levantada a su nombre y deja de listarse")
    void listarYLevantar() {
        Puesta p = restringido();

        assertThat(listar(p.gestor()).items())
                .extracting(ListarRestriccionesDeCobranza.Restringido::restriccionId)
                .contains(p.restriccionId());
        assertThat(levantar(p.restriccionId(), p.gestor())).isTrue();
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM garantia.lista_restriccion_interna
                         WHERE id = ? AND retirado_por = ? AND motivo_retiro = 'Pago verificado'
                        """,
                        p.restriccionId(),
                        p.gestor().usuarioId()))
                .isEqualTo(1);
        assertThat(listar(p.gestor()).items())
                .extracting(ListarRestriccionesDeCobranza.Restringido::restriccionId)
                .doesNotContain(p.restriccionId());
    }

    @Test
    @DisplayName(
            "Dada una restricción fuera del alcance de cobranza · Cuando Cobranza pide levantarla · Entonces no se lista y responde igual que una inexistente")
    void fueraDelAlcance() {
        Puesta p = restringido();
        dslFixtura.execute(
                "UPDATE garantia.lista_restriccion_interna SET registro_origen_id = NULL WHERE id = ?",
                p.restriccionId());

        assertThat(listar(p.gestor()).items())
                .extracting(ListarRestriccionesDeCobranza.Restringido::restriccionId)
                .doesNotContain(p.restriccionId());
        assertThat(levantar(p.restriccionId(), p.gestor()))
                .isEqualTo(levantar(UUID.randomUUID(), p.gestor()))
                .isFalse();
        assertThat(sinLevantar(p.restriccionId())).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dada una restricción propia · Cuando la persona con permiso de cobranza la consulta o pide levantarla · Entonces no la ve ni la levanta")
    void laPropiaNo() {
        Puesta p = restringido();
        ContextoSesion suyo = contextoDe(p.usuario());

        assertThat(listar(suyo).items())
                .extracting(ListarRestriccionesDeCobranza.Restringido::restriccionId)
                .doesNotContain(p.restriccionId());
        assertThat(levantar(p.restriccionId(), suyo)).isFalse();
        assertThat(sinLevantar(p.restriccionId())).isEqualTo(1);
    }
}
