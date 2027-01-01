package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDeclaracion;
import bo.aportaya.garantia.aplicacion.CU27RestringirDeudor.EntradaRestriccion;
import bo.aportaya.garantia.aplicacion.ConsultarRestriccion;
import bo.aportaya.garantia.aplicacion.ListarRestriccionesDeCobranza;
import bo.aportaya.garantia.infraestructura.DeudaDeLaPersona;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.garantia.infraestructura.GestionRepositorio;
import bo.aportaya.garantia.infraestructura.RestriccionesDeCobranza;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** CU-27 · lo que Cobranza ve y puede levantar desde su pantalla. */
class CU27CobranzaTest extends BaseDeGarantia {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private record Puesta(UUID usuario, UUID restriccionId, ContextoSesion gestor) {}

    private Puesta restringido() {
        return restringido(true);
    }

    /** Con {@code cubierto} en falso no queda fila de deuda: el fondo no pago nada. */
    private Puesta restringido(boolean cubierto) {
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
        if (cubierto) {
            fixturaDeDeudor.cubiertoPorElFondo(expediente.expedienteId(), "800.00", gestor.usuarioId(), true);
        }
        var salida = transaccion.execute(t -> restriccionCU.restringir(
                new EntradaRestriccion(
                        expediente.expedienteId(), "LIMITADO", "Deuda sin regularizar", Optional.empty()),
                ComoElServicio.operador(gestor)));
        return new Puesta(usuario, salida.restriccionId(), gestor);
    }

    private ListarRestriccionesDeCobranza.Pagina listar(ContextoSesion quien) {
        var listado = new ListarRestriccionesDeCobranza(
                new Datos(dsl),
                new RestriccionesDeCobranza(),
                new DeudaDeLaPersona(new ExpedienteRepositorio()),
                RELOJ);
        return transaccion.execute(t -> listado.ejecutar(1, 100, ComoElServicio.operador(quien), "127.0.0.1"));
    }

    private ListarRestriccionesDeCobranza.Restringido enLaLista(Puesta p) {
        return listar(p.gestor()).items().stream()
                .filter(x -> x.restriccionId().equals(p.restriccionId()))
                .findFirst()
                .orElseThrow();
    }

    private ConsultarRestriccion.Restriccion loQueVe(UUID usuario) {
        var consulta = new ConsultarRestriccion(
                new Datos(dsl), new GestionRepositorio(), new DeudaDeLaPersona(new ExpedienteRepositorio()), RELOJ);
        return transaccion.execute(t -> consulta.ejecutar(usuario, contextoDe(usuario), "127.0.0.1"));
    }

    private void estadoDeLaDeuda(UUID usuario, String estado) {
        dslFixtura.execute("UPDATE garantia.deuda_participante SET estado = ? WHERE usuario_id = ?", estado, usuario);
    }

    private void comprobarDeuda(Puesta p, List<Dinero> viva, List<Dinero> castigada, boolean sinConfirmar) {
        var fila = enLaLista(p);
        assertThat(fila.deudaViva()).isEqualTo(viva);
        assertThat(fila.deudaCastigada()).isEqualTo(castigada);
        assertThat(fila.deudaSinConfirmar()).isEqualTo(sinConfirmar);
        var propia = loQueVe(p.usuario());
        assertThat(propia.porMoneda()).isEqualTo(viva);
        assertThat(propia.deudaCastigada()).isEqualTo(castigada);
        assertThat(propia.deudaSinConfirmar()).isEqualTo(sinConfirmar);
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

    @ParameterizedTest
    @ValueSource(strings = {"VIGENTE", "EN_MORA", "EN_PLAN_DE_PAGO", "JUDICIALIZADA"})
    @DisplayName(
            "Dado un restringido cuya deuda sigue viva · Cuando se consulta · Entonces el importe figura en la lista y en lo que ve la persona")
    void deudaViva(String estado) {
        Puesta p = restringido();
        estadoDeLaDeuda(p.usuario(), estado);

        comprobarDeuda(p, List.of(Dinero.de("800.00", Moneda.BOB)), List.of(), false);
        assertThat(loQueVe(p.usuario()).montoQueLaLevanta()).isEqualByComparingTo("800.00");
    }

    @Test
    @DisplayName(
            "Dado un restringido con la deuda castigada · Cuando se consulta · Entonces figura como dada por perdida y no como sin deuda")
    void deudaCastigada() {
        Puesta p = restringido();
        estadoDeLaDeuda(p.usuario(), "CASTIGADA");

        comprobarDeuda(p, List.of(), List.of(Dinero.de("800.00", Moneda.BOB)), false);
        assertThat(loQueVe(p.usuario()).montoQueLaLevanta()).isNull();
    }

    @Test
    @DisplayName(
            "Dado un restringido sin fila de deuda · Cuando se consulta · Entonces debe el monto involucrado del expediente")
    void sinFilaDeDeuda() {
        Puesta p = restringido(false);

        comprobarDeuda(p, List.of(Dinero.de("800.00", Moneda.BOB)), List.of(), false);
    }

    @Test
    @DisplayName(
            "Dado un restringido sin fila de deuda y con el expediente cerrado · Cuando se consulta · Entonces el importe queda sin confirmar")
    void sinFilaYCerrado() {
        Puesta p = restringido(false);
        dslFixtura.execute(
                """
                INSERT INTO garantia.historial_estado_incumplimiento
                    (id, registro_id, estado_anterior, estado_nuevo, motivo, es_automatico, fecha_hora)
                SELECT gen_random_uuid(), registro_origen_id, 'NOTIFICADO', 'SUBSANADO', 'cerrado', true, now()
                  FROM garantia.lista_restriccion_interna WHERE id = ?
                """,
                p.restriccionId());

        comprobarDeuda(p, List.of(), List.of(), true);
        assertThat(loQueVe(p.usuario()).montoQueLaLevanta()).isNull();
    }

    @Test
    @DisplayName("Dado un restringido con la deuda pagada · Cuando se consulta · Entonces consta que no debe")
    void deudaPagada() {
        Puesta p = restringido();
        estadoDeLaDeuda(p.usuario(), "PAGADA");

        comprobarDeuda(p, List.of(), List.of(), false);
        assertThat(loQueVe(p.usuario()).montoQueLaLevanta()).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName(
            "Dada una restricción ya vencida · Cuando Cobranza pide levantarla · Entonces no la levanta ni avisa un levantamiento")
    void vencidaNo() {
        Puesta p = restringido();
        dslFixtura.execute(
                """
                UPDATE garantia.lista_restriccion_interna
                   SET incluido_en = now() - interval '30 days', vigente_hasta = now() - interval '1 day'
                 WHERE id = ?
                """,
                p.restriccionId());

        assertThat(levantar(p.restriccionId(), p.gestor())).isFalse();
        assertThat(sinLevantar(p.restriccionId())).isEqualTo(1);
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM garantia.evento_dominio
                         WHERE tipo = 'garantia.restriccion_levantada' AND agregado_id = ?
                        """,
                        p.restriccionId()))
                .isZero();
    }
}
