package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDeclaracion;
import bo.aportaya.garantia.aplicacion.ConsultarRestriccion;
import bo.aportaya.garantia.infraestructura.DeudaDeLaPersona;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.garantia.infraestructura.GestionRepositorio;
import bo.aportaya.garantia.infraestructura.RestriccionesDeCobranza;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-27 · cuanto levanta una restriccion, contra PostgreSQL real (B-10).
 *
 * <p>La deuda viva se suma <b>por moneda</b>: antes la consulta sumaba el saldo de una deuda en BOB con el de una en
 * USD y devolvia un numero que no era ninguna de las dos (regla 91.1.2). Cada caso arma las deudas en la base y lee
 * lo que devuelve el caso de uso, con la consulta real de {@link DeudaDeLaPersona}.
 */
class CU27ConsultarRestriccionTest extends BaseDeGarantia {

    private final GestionRepositorio gestion = new GestionRepositorio();
    private final ConsultarRestriccion consulta = new ConsultarRestriccion(
            new Datos(dsl),
            gestion,
            new DeudaDeLaPersona(new ExpedienteRepositorio()),
            new RestriccionesDeCobranza(),
            Reloj.delSistema());

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    /** Un expediente propio del usuario, en un grupo propio: la deuda exige su registro (registro_id es unico). */
    private UUID expediente(UUID usuario, ContextoSesion gestor) {
        var escenario = fixtura.escenario(usuario);
        return transaccion
                .execute(t -> expedienteCU.declarar(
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
                                Dinero.de("500.00", Moneda.BOB),
                                30,
                                true,
                                "LOG_SISTEMA",
                                "Vencido y sin pago",
                                null,
                                null),
                        ComoElServicio.operador(gestor)))
                .expedienteId();
    }

    private void restringir(UUID usuario, Dinero adeudado) {
        gestion.restringir(
                dslFixtura,
                usuario,
                null, // sin expediente de origen: la base no deja restringir por uno que no esta firme (R-GAR-21)
                "Deuda sin regularizar",
                "LIMITADO",
                adeudado,
                OffsetDateTime.now().minusDays(1),
                null);
    }

    private ConsultarRestriccion.Restriccion consultar(UUID usuario) {
        return transaccion.execute(t -> consulta.ejecutar(usuario, contextoDe(usuario), "10.0.0.8"));
    }

    @Test
    @DisplayName("Dado un restringido con dos deudas vivas en BOB · Entonces moneda BOB y porMoneda con la suma")
    void unaSolaMonedaBob() {
        UUID usuario = fixtura.usuario();
        ContextoSesion gestor = contextoDe(fixtura.usuario());
        UUID e1 = expediente(usuario, gestor);
        UUID e2 = expediente(usuario, gestor);
        fixturaDeDeudor.deuda(e1, "300.00", Moneda.BOB, "VIGENTE");
        fixturaDeDeudor.deuda(e2, "400.50", Moneda.BOB, "VIGENTE");
        restringir(usuario, Dinero.de("700.50", Moneda.BOB));

        var r = consultar(usuario);

        assertThat(r.vigente()).isTrue();
        assertThat(r.moneda()).contains(Moneda.BOB);
        assertThat(r.porMoneda()).containsExactly(Dinero.de("700.50", Moneda.BOB));
        assertThat(r.montoQueLaLevanta()).isEqualByComparingTo("700.50");
    }

    @Test
    @DisplayName("Dado un restringido con deuda viva solo en USD · Entonces moneda USD: la moneda sale de la fila")
    void unaSolaMonedaUsd() {
        UUID usuario = fixtura.usuario();
        ContextoSesion gestor = contextoDe(fixtura.usuario());
        UUID e1 = expediente(usuario, gestor);
        fixturaDeDeudor.deuda(e1, "45.50", Moneda.USD, "VIGENTE");
        restringir(usuario, Dinero.de("45.50", Moneda.USD));

        var r = consultar(usuario);

        assertThat(r.moneda()).contains(Moneda.USD);
        assertThat(r.porMoneda()).containsExactly(Dinero.de("45.50", Moneda.USD));
        assertThat(r.montoQueLaLevanta()).isEqualByComparingTo("45.50");
    }

    @Test
    @DisplayName(
            "Dado un restringido con deudas vivas en BOB y en USD · Entonces moneda vacia, montoQueLaLevanta null y una suma correcta por moneda; la deuda PAGADA no cuenta")
    void variasMonedas() {
        UUID usuario = fixtura.usuario();
        ContextoSesion gestor = contextoDe(fixtura.usuario());
        UUID e1 = expediente(usuario, gestor);
        UUID e2 = expediente(usuario, gestor);
        UUID e3 = expediente(usuario, gestor);
        UUID e4 = expediente(usuario, gestor);
        fixturaDeDeudor.deuda(e1, "300.00", Moneda.BOB, "VIGENTE");
        fixturaDeDeudor.deuda(e2, "400.00", Moneda.BOB, "VIGENTE");
        fixturaDeDeudor.deuda(e3, "45.50", Moneda.USD, "VIGENTE");
        // Una deuda ya pagada no levanta nada: el filtro por estado sigue mandando.
        fixturaDeDeudor.deuda(e4, "999.00", Moneda.USD, "PAGADA");
        restringir(usuario, Dinero.de("700.00", Moneda.BOB));

        var r = consultar(usuario);

        assertThat(r.vigente()).isTrue();
        assertThat(r.moneda()).isEmpty();
        assertThat(r.porMoneda()).containsExactly(Dinero.de("700.00", Moneda.BOB), Dinero.de("45.50", Moneda.USD));
        // R7-20: el campo viejo no suma monedas distintas (regla 91.1.2). Con mas de una, no hay un
        // numero que decir: null, y quien consulta lee porMoneda.
        assertThat(r.montoQueLaLevanta()).isNull();
    }

    @Test
    @DisplayName("Dado un restringido sin deudas vivas · Entonces moneda vacia, porMoneda vacio y monto cero")
    void sinDeudasVivas() {
        UUID usuario = fixtura.usuario();
        ContextoSesion gestor = contextoDe(fixtura.usuario());
        UUID e1 = expediente(usuario, gestor);
        fixturaDeDeudor.deuda(e1, "300.00", Moneda.BOB, "PAGADA");
        restringir(usuario, Dinero.de("300.00", Moneda.BOB));

        var r = consultar(usuario);

        assertThat(r.vigente()).isTrue();
        assertThat(r.moneda()).isEmpty();
        assertThat(r.porMoneda()).isEmpty();
        assertThat(r.montoQueLaLevanta()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    @DisplayName("Dado un usuario con deuda viva pero sin restriccion vigente · Entonces no vigente y porMoneda vacio")
    void sinRestriccion() {
        UUID usuario = fixtura.usuario();
        ContextoSesion gestor = contextoDe(fixtura.usuario());
        UUID e1 = expediente(usuario, gestor);
        fixturaDeDeudor.deuda(e1, "300.00", Moneda.BOB, "VIGENTE");

        var r = consultar(usuario);

        assertThat(r.vigente()).isFalse();
        assertThat(r.moneda()).isEmpty();
        assertThat(r.porMoneda()).isEmpty();
        assertThat(r.montoQueLaLevanta()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    @DisplayName(
            "rechaza · D9 fila 16: con el rol real, consultar a un TERCERO deja 1 fila de rastro sobre el; sin origen no se lee")
    void consultarUnTerceroDejaRastro() {
        UUID usuario = fixtura.usuario();
        UUID organizador = fixtura.usuario();

        transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_garantia");
            return consulta.ejecutar(usuario, contextoDe(organizador), "10.0.0.8");
        });

        assertThat(((Number) dslFixtura.fetchValue(
                                "SELECT count(*) FROM comun.registro_acceso_datos WHERE usuario_consultor_id = ? AND usuario_afectado_id = ?",
                                organizador,
                                usuario))
                        .longValue())
                .isEqualTo(1);

        UUID otro = fixtura.usuario();
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> transaccion.execute(t -> {
                    dsl.execute("SET LOCAL ROLE svc_garantia");
                    return consulta.ejecutar(usuario, contextoDe(otro), null);
                }))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(((Number) dslFixtura.fetchValue(
                                "SELECT count(*) FROM comun.registro_acceso_datos WHERE usuario_consultor_id = ?",
                                otro))
                        .longValue())
                .isZero();
    }
}
