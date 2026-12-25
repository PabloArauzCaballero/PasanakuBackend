package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.notificaciones.aplicacion.AvisosConsultados.DesembolsoAcreditado;
import bo.aportaya.notificaciones.aplicacion.AvisosConsultados.DesembolsoDevuelto;
import bo.aportaya.notificaciones.aplicacion.AvisosConsultados.GrupoIniciado;
import bo.aportaya.notificaciones.aplicacion.AvisosConsultados.Resultado;
import bo.aportaya.notificaciones.aplicacion.AvisosConsultados.SorteoRevelado;
import bo.aportaya.notificaciones.dominio.puertos.DuenoNoDisponible;
import bo.aportaya.notificaciones.dominio.puertos.EntregasParaAvisos.Entrega;
import bo.aportaya.notificaciones.dominio.puertos.GruposParaAvisos.Grupo;
import bo.aportaya.notificaciones.dominio.puertos.GruposParaAvisos.Integrante;
import bo.aportaya.notificaciones.dominio.puertos.RespuestaFueraDeContrato;
import bo.aportaya.notificaciones.dominio.puertos.SaldoDelMayor.Saldo;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H1.S4.M1, M2 y M4 (D-16) · los hechos cuyo evento no trae al destinatario se avisan consultando al dueño. PostgreSQL
 * real, catálogo REAL sembrado, rol {@code svc_notificaciones}; los dueños son DOBLES ({@link DoblesDeLosDuenos}) en
 * los tres niveles de la regla 65: correcto, límite e inválido (dueño caído, dueño que contradice al evento).
 */
class CU80AvisosConsultadosTest extends BaseDeAvisosConsultados {

    private static final LocalDate SORTEO = LocalDate.parse("2026-12-10");

    private record Armado(UUID grupoId, UUID p1, UUID u1, UUID p2, UUID u2) {}

    private Armado grupoDeDos(LocalDate fechaSorteo, boolean conTurnos) {
        var a = new Armado(
                UUID.randomUUID(), UUID.randomUUID(), fixtura.usuario(), UUID.randomUUID(), fixtura.usuario());
        grupos.grupos.put(
                a.grupoId(),
                new Grupo(
                        a.grupoId(),
                        "Pasanaku sintetico",
                        2,
                        fechaSorteo,
                        List.of(
                                new Integrante(
                                        a.p1(),
                                        a.u1(),
                                        conTurnos ? 2 : null,
                                        conTurnos ? LocalDate.parse("2027-01-04") : null),
                                new Integrante(
                                        a.p2(),
                                        a.u2(),
                                        conTurnos ? 1 : null,
                                        conTurnos ? LocalDate.parse("2026-12-04") : null))));
        return a;
    }

    private Resultado iniciar(UUID evento, Armado a) {
        return comoRolReal(() ->
                avisos.alIniciarGrupo(new GrupoIniciado(evento, a.grupoId(), 2, List.of(a.p1(), a.p2())), sistema()));
    }

    @Test
    @DisplayName(
            "Dado un grupo iniciado cuyo evento solo trae a los participantes · Cuando notificaciones lo consume y grupos da los titulares y la fecha del sorteo · Entonces cada titular tiene un aviso GRUPO_COMPLETO y el mismo evento otra vez no suma ni vuelve a consultar")
    void grupoCompletoCorrecto() {
        var a = grupoDeDos(SORTEO, false);
        UUID evento = UUID.randomUUID();

        assertThat(iniciar(evento, a)).isEqualTo(Resultado.AVISADO);

        assertThat(inApp("GRUPO_COMPLETO:" + a.grupoId() + ":" + a.u1() + ":IN_APP"))
                .isEqualTo("El grupo Pasanaku sintetico llenó sus 2 cupos. El sorteo de turnos es el 10/12/2026.");
        assertThat(inApp("GRUPO_COMPLETO:" + a.grupoId() + ":" + a.u2() + ":IN_APP"))
                .isNotNull();
        int envios = enviosConPrefijo("GRUPO_COMPLETO:" + a.grupoId());
        int consultas = grupos.consultados.size();

        assertThat(iniciar(evento, a)).isEqualTo(Resultado.YA_PROCESADO);
        assertThat(enviosConPrefijo("GRUPO_COMPLETO:" + a.grupoId())).isEqualTo(envios);
        assertThat(grupos.consultados).hasSize(consultas);
    }

    @Test
    @DisplayName(
            "Dado un grupo iniciado que grupos no tiene o que todavía no tiene fecha de sorteo · Cuando notificaciones lo consume · Entonces no sale ningún aviso y el evento queda consumido")
    void grupoCompletoLimite() {
        var sinFecha = grupoDeDos(null, false);
        UUID evento = UUID.randomUUID();
        assertThat(iniciar(evento, sinFecha)).isEqualTo(Resultado.SIN_AVISO);
        assertThat(iniciar(evento, sinFecha)).isEqualTo(Resultado.YA_PROCESADO);
        assertThat(enviosConPrefijo("GRUPO_COMPLETO:" + sinFecha.grupoId())).isZero();

        var inexistente = new Armado(UUID.randomUUID(), UUID.randomUUID(), null, UUID.randomUUID(), null);
        assertThat(iniciar(UUID.randomUUID(), inexistente)).isEqualTo(Resultado.SIN_AVISO);
    }

    @Test
    @DisplayName(
            "rechaza grupos caido: falla reintentable SIN marcar consumido; cuando grupos vuelve, el mismo evento avisa una vez")
    void grupoCaidoSeReintenta() {
        var a = grupoDeDos(SORTEO, false);
        UUID evento = UUID.randomUUID();
        grupos.caido = true;

        assertThatThrownBy(() -> iniciar(evento, a))
                .isInstanceOf(DuenoNoDisponible.class)
                .isNotInstanceOf(IllegalArgumentException.class);
        assertThat(contar("SELECT count(*)::int FROM notificaciones.evento_consumido WHERE id_evento = ?", evento))
                .isZero();

        grupos.caido = false;
        assertThat(iniciar(evento, a)).isEqualTo(Resultado.AVISADO);
        assertThat(inApp("GRUPO_COMPLETO:" + a.grupoId() + ":" + a.u1() + ":IN_APP"))
                .isNotNull();
    }

    @Test
    @DisplayName(
            "rechaza grupos que contradice al evento (otros cupos, o falta un titular del evento): fuera de contrato, cola muerta sin reintento, nada sale")
    void grupoQueContradiceAlEvento() {
        var a = grupoDeDos(SORTEO, false);
        assertThatThrownBy(() -> comoRolReal(() -> avisos.alIniciarGrupo(
                        new GrupoIniciado(
                                UUID.randomUUID(), a.grupoId(), 3, List.of(a.p1(), a.p2(), UUID.randomUUID())),
                        sistema())))
                .isInstanceOf(RespuestaFueraDeContrato.class)
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> comoRolReal(() -> avisos.alIniciarGrupo(
                        new GrupoIniciado(UUID.randomUUID(), a.grupoId(), 2, List.of(a.p1(), UUID.randomUUID())),
                        sistema())))
                .isInstanceOf(RespuestaFueraDeContrato.class);
        assertThat(enviosConPrefijo("GRUPO_COMPLETO:" + a.grupoId())).isZero();
    }

    @Test
    @DisplayName(
            "Dado un sorteo revelado · Cuando grupos da los turnos · Entonces cada titular recibe SORTEO_REALIZADO con su turno, el total y la fecha de su entrega")
    void sorteoRealizado() {
        var a = grupoDeDos(SORTEO, true);
        UUID evento = UUID.randomUUID();

        assertThat(comoRolReal(() -> avisos.alRevelarSorteo(new SorteoRevelado(evento, a.grupoId()), sistema())))
                .isEqualTo(Resultado.AVISADO);
        assertThat(inApp("SORTEO_REALIZADO:" + a.grupoId() + ":" + a.u2() + ":IN_APP"))
                .isEqualTo(
                        "Se sortearon los turnos del grupo Pasanaku sintetico. Te tocó el turno 1 de 2, el 04/12/2026.");
        assertThat(inApp("SORTEO_REALIZADO:" + a.grupoId() + ":" + a.u1() + ":IN_APP"))
                .contains("el turno 2 de 2, el 04/01/2027.");
        assertThat(comoRolReal(() -> avisos.alRevelarSorteo(new SorteoRevelado(evento, a.grupoId()), sistema())))
                .isEqualTo(Resultado.YA_PROCESADO);
    }

    @Test
    @DisplayName(
            "rechaza un sorteo revelado con un titular sin turno: grupos contradice al evento (cola muerta), nada sale")
    void sorteoConTitularSinTurno() {
        var sinTurnos = grupoDeDos(SORTEO, false);
        assertThatThrownBy(() -> comoRolReal(() ->
                        avisos.alRevelarSorteo(new SorteoRevelado(UUID.randomUUID(), sinTurnos.grupoId()), sistema())))
                .isInstanceOf(RespuestaFueraDeContrato.class);
        assertThat(enviosConPrefijo("SORTEO_REALIZADO:" + sinTurnos.grupoId())).isZero();
    }

    private static final UUID PAGO = UUID.randomUUID();

    private UUID entregaDe(Armado a, String neto) {
        UUID entrega = UUID.randomUUID();
        entregas.entregas.put(entrega, new Entrega(entrega, a.grupoId(), a.u2(), 1, new BigDecimal(neto), "BOB"));
        return entrega;
    }

    private Resultado acreditar(UUID evento, UUID entrega, String monto, String moneda) {
        return comoRolReal(() -> avisos.alAcreditarDesembolso(
                new DesembolsoAcreditado(evento, entrega, PAGO, new BigDecimal(monto), moneda), sistema()));
    }

    @Test
    @DisplayName(
            "Dado un desembolso acreditado · Cuando entregas da el beneficiario y un neto igual al monto del evento y el mayor da el saldo · Entonces el beneficiario recibe ENTREGA_ACREDITADA una sola vez")
    void entregaAcreditada() {
        var a = grupoDeDos(SORTEO, true);
        UUID entrega = entregaDe(a, "950.00");
        mayor.saldos.put(a.u2(), new Saldo(new BigDecimal("1200.50"), "BOB"));
        UUID evento = UUID.randomUUID();

        assertThat(acreditar(evento, entrega, "950.00", "BOB")).isEqualTo(Resultado.AVISADO);
        assertThat(inApp("ENTREGA_ACREDITADA:" + entrega + ":" + PAGO + ":IN_APP"))
                .isEqualTo(
                        "Acreditamos 950.00 BOB del grupo Pasanaku sintetico, turno 1. Saldo disponible: 1200.50 BOB.");
        assertThat(acreditar(evento, entrega, "950.00", "BOB")).isEqualTo(Resultado.YA_PROCESADO);
        assertThat(contar(
                        "SELECT count(*)::int FROM notificaciones.envio_notificacion WHERE clave_idempotencia = ?",
                        "ENTREGA_ACREDITADA:" + entrega + ":" + PAGO + ":IN_APP"))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un desembolso acreditado sin saldo en el mayor o cuya entrega no existe · Cuando notificaciones lo consume · Entonces no sale ningún aviso y el evento queda consumido")
    void entregaSinDatos() {
        var a = grupoDeDos(SORTEO, true);
        UUID sinSaldo = entregaDe(a, "950.00");
        UUID evento = UUID.randomUUID();
        assertThat(acreditar(evento, sinSaldo, "950.00", "BOB")).isEqualTo(Resultado.SIN_AVISO);
        assertThat(acreditar(evento, sinSaldo, "950.00", "BOB")).isEqualTo(Resultado.YA_PROCESADO);
        assertThat(acreditar(UUID.randomUUID(), UUID.randomUUID(), "1.00", "BOB"))
                .isEqualTo(Resultado.SIN_AVISO);
        assertThat(enviosConPrefijo("ENTREGA_ACREDITADA:" + sinSaldo)).isZero();
    }

    @Test
    @DisplayName(
            "Dado un desembolso acreditado de neto cero con saldo cero · Cuando notificaciones lo consume · Entonces el aviso sale con los importes en cero y su moneda")
    void entregaNetoCero() {
        var a = grupoDeDos(SORTEO, true);
        mayor.saldos.put(a.u2(), new Saldo(BigDecimal.ZERO, "BOB"));
        UUID netoCero = entregaDe(a, "0.00");
        assertThat(acreditar(UUID.randomUUID(), netoCero, "0.00", "BOB")).isEqualTo(Resultado.AVISADO);
        assertThat(inApp("ENTREGA_ACREDITADA:" + netoCero + ":" + PAGO + ":IN_APP"))
                .isEqualTo("Acreditamos 0.00 BOB del grupo Pasanaku sintetico, turno 1. Saldo disponible: 0 BOB.");
    }

    @Test
    @DisplayName(
            "rechaza dos fuentes que no coinciden: neto de entregas distinto del monto del evento, u otra moneda; y entregas caido es reintentable")
    void entregaInvalida() {
        var a = grupoDeDos(SORTEO, true);
        mayor.saldos.put(a.u2(), new Saldo(new BigDecimal("10.00"), "BOB"));
        UUID entrega = entregaDe(a, "950.00");

        assertThatThrownBy(() -> acreditar(UUID.randomUUID(), entrega, "950.01", "BOB"))
                .isInstanceOf(RespuestaFueraDeContrato.class);
        assertThatThrownBy(() -> acreditar(UUID.randomUUID(), entrega, "950.00", "USD"))
                .isInstanceOf(RespuestaFueraDeContrato.class);
        entregas.caido = true;
        assertThatThrownBy(() -> acreditar(UUID.randomUUID(), entrega, "950.00", "BOB"))
                .isInstanceOf(DuenoNoDisponible.class);
        assertThat(enviosConPrefijo("ENTREGA_ACREDITADA:" + entrega)).isZero();
    }

    private Resultado devolver(UUID evento, UUID entrega, UUID orden, String monto, String motivo) {
        return comoRolReal(() -> avisos.alDevolverDesembolso(
                new DesembolsoDevuelto(evento, entrega, orden, new BigDecimal(monto), "BOB", motivo), sistema()));
    }

    @Test
    @DisplayName(
            "Dado un cobro que el banco devolvió porque la cuenta está cerrada · Cuando notificaciones lo consume · Entonces el beneficiario recibe una sola vez qué corregir y que su plata sigue reservada")
    void entregaDevuelta() {
        var a = grupoDeDos(SORTEO, true);
        UUID entrega = entregaDe(a, "950.00");
        UUID orden = UUID.randomUUID();
        UUID evento = UUID.randomUUID();

        assertThat(devolver(evento, entrega, orden, "950.00", "CUENTA_CERRADA")).isEqualTo(Resultado.AVISADO);
        assertThat(devolver(evento, entrega, orden, "950.00", "CUENTA_CERRADA")).isEqualTo(Resultado.YA_PROCESADO);
        assertThat(inApp("ENTREGA_DEVUELTA:" + orden + ":IN_APP"))
                .isEqualTo(
                        "El banco devolvió 950.00 BOB de tu turno 1 en el grupo Pasanaku sintetico. La cuenta está cerrada: registrá otra cuenta a tu nombre. Tu plata no se perdió: sigue reservada para tu turno.");
        assertThat(enviosConPrefijo("ENTREGA_DEVUELTA:" + orden)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un cobro devuelto y vuelto a pagar · Cuando se acredita el segundo pago · Entonces el beneficiario también recibe ese aviso")
    void elSegundoPagoTambienSeAvisa() {
        var a = grupoDeDos(SORTEO, true);
        mayor.saldos.put(a.u2(), new Saldo(new BigDecimal("10.00"), "BOB"));
        UUID entrega = entregaDe(a, "950.00");
        UUID segundoPago = UUID.randomUUID();
        acreditar(UUID.randomUUID(), entrega, "950.00", "BOB");
        devolver(UUID.randomUUID(), entrega, UUID.randomUUID(), "950.00", "OTRO");

        comoRolReal(() -> avisos.alAcreditarDesembolso(
                new DesembolsoAcreditado(UUID.randomUUID(), entrega, segundoPago, new BigDecimal("950.00"), "BOB"),
                sistema()));

        assertThat(inApp("ENTREGA_ACREDITADA:" + entrega + ":" + segundoPago + ":IN_APP"))
                .contains("950.00 BOB");
    }

    @Test
    @DisplayName("rechaza una devolución cuyo monto no es el neto de la entrega, y sin entrega no avisa a nadie")
    void devolucionInvalida() {
        var a = grupoDeDos(SORTEO, true);
        UUID entrega = entregaDe(a, "950.00");
        assertThatThrownBy(() -> devolver(UUID.randomUUID(), entrega, UUID.randomUUID(), "949.99", "OTRO"))
                .isInstanceOf(RespuestaFueraDeContrato.class);
        assertThat(devolver(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "1.00", "OTRO"))
                .isEqualTo(Resultado.SIN_AVISO);
    }
}
