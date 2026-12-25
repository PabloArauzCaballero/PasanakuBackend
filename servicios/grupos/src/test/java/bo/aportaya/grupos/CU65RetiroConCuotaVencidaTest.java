package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import bo.aportaya.grupos.aplicacion.CU65Retirarse.EntradaRetiro;
import bo.aportaya.grupos.aplicacion.VerAntesDeRetirarse;
import bo.aportaya.grupos.infraestructura.RetiroRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Con una cuota vencida nadie sale del grupo sin pagarla. {@code aportes} es un doble de contrato (cuanto hay vencido). */
class CU65RetiroConCuotaVencidaTest extends BaseDeCicloCompleto {

    @Test
    @DisplayName(
            "Dado quien tiene una cuota vencida, aunque esté en su plazo de gracia · Cuando pide retirarse · Entonces se rechaza con el importe que debe, sigue en el grupo con su cupo y, al pagarla, puede irse")
    void primeroPaga() {
        UUID grupo = iniciado();
        Turno ultimo = turnos(grupo).get(2);
        confirmarCuotas(ultimo, java.time.OffsetDateTime.now().minusMinutes(1));

        var rechazo = catchThrowableOfType(ErrorDeNegocio.class, () -> pedirRetiroDebiendo(ultimo, "100.00", "100.00"));

        assertThat(rechazo.codigo().toString()).isEqualTo("AP-CU65-06");
        assertThat(rechazo.detalle()).containsEntry("monto", "100.00").containsEntry("moneda", "BOB");
        assertThat(situacion(ultimo)).isEqualTo("ACTIVO/1/0");

        pedirRetiroDebiendo(ultimo, "200.00", "0.00");
        assertThat(situacion(ultimo)).isEqualTo("RETIRADO/0/1");
    }

    @Test
    @DisplayName("rechaza: quien ya cobró y debe una cuota vencida recibe AP-CU65-02, con todo lo que le falta aportar")
    void quienYaCobro() {
        UUID grupo = iniciado();
        List<Turno> turnos = turnos(grupo);
        entregar(grupo, turnos.get(0), UUID.randomUUID());
        confirmarCuotas(turnos.get(0), java.time.OffsetDateTime.now().minusMinutes(1));

        var rechazo = catchThrowableOfType(
                ErrorDeNegocio.class, () -> pedirRetiroDebiendo(turnos.get(0), "100.00", "100.00"));

        assertThat(rechazo.codigo().toString()).isEqualTo("AP-CU65-02");
        assertThat(situacion(turnos.get(0))).isEqualTo("ACTIVO/1/0");
    }

    @Test
    @DisplayName(
            "Dado quien piensa en retirarse · Cuando pregunta cómo quedaría · Entonces ve cuánto se le devolvería y desde cuándo, sigue en el grupo, y al pedirlo recibe esa misma cuenta")
    void previa() {
        UUID grupo = iniciado();
        Turno ultimo = turnos(grupo).get(2);
        confirmarCuotas(ultimo, java.time.OffsetDateTime.now().minusMinutes(1));

        var previa = verAntes(ultimo, "200.00", "0.00", titularDe(ultimo));

        assertThat(previa.posicion().monto().monto()).isEqualByComparingTo("200.00");
        assertThat(previa.desde().orElseThrow())
                .hasToString(uno("SELECT max(fecha_entrega_prevista) FROM grupos.periodo WHERE grupo_id = ?", grupo));
        assertThat(situacion(ultimo)).isEqualTo("ACTIVO/1/0");
        assertThat(pedirRetiroDebiendo(ultimo, "200.00", "0.00").posicion()).isEqualTo(previa.posicion());

        var yaSeFue =
                catchThrowableOfType(ErrorDeNegocio.class, () -> verAntes(ultimo, "200.00", "0.00", titularDe(ultimo)));
        assertThat(yaSeFue.codigo().toString()).isEqualTo("AP-CU65-01");
    }

    @Test
    @DisplayName(
            "Dado quien confirma su retiro con una cuenta que ya cambió · Cuando lo pide · Entonces se rechaza con AP-CU65-08 y sigue en el grupo, y con la cuenta de ahora puede irse")
    void laCuentaCambio() {
        UUID grupo = iniciado();
        Turno ultimo = turnos(grupo).get(2);
        confirmarCuotas(ultimo, java.time.OffsetDateTime.now().minusMinutes(1));

        var rechazo = catchThrowableOfType(
                ErrorDeNegocio.class,
                () -> pedirRetiroHabiendoVisto(ultimo, "200.00", "0.00", java.util.Optional.of("100.00")));
        assertThat(rechazo.codigo().toString()).isEqualTo("AP-CU65-08");
        assertThat(situacion(ultimo)).isEqualTo("ACTIVO/1/0");

        pedirRetiroHabiendoVisto(ultimo, "200.00", "0.00", java.util.Optional.of("200.00"));
        assertThat(situacion(ultimo)).isEqualTo("RETIRADO/0/1");
    }

    @Test
    @DisplayName("rechaza: la previa dice el mismo impedimento que el pedido, y nadie ve la de un compañero")
    void previaRechazada() {
        UUID grupo = iniciado();
        List<Turno> turnos = turnos(grupo);
        Turno ultimo = turnos.get(2);
        confirmarCuotas(ultimo, java.time.OffsetDateTime.now().minusMinutes(1));

        var debe = catchThrowableOfType(
                ErrorDeNegocio.class, () -> verAntes(ultimo, "100.00", "100.00", titularDe(ultimo)));
        assertThat(debe.codigo().toString()).isEqualTo("AP-CU65-06");
        assertThat(debe.detalle()).containsEntry("monto", "100.00");

        var ajena = catchThrowableOfType(
                ErrorDeNegocio.class, () -> verAntes(ultimo, "100.00", "0.00", titularDe(turnos.get(1))));
        assertThat(ajena.codigo().toString()).isEqualTo("AP-CU65-01");
    }

    private static UUID titularDe(Turno t) {
        return UUID.fromString(uno("SELECT usuario_id FROM grupos.participante WHERE id = ?", t.participanteId()));
    }

    private static VerAntesDeRetirarse.Previa verAntes(Turno t, String aportado, String vencido, UUID quien) {
        var ver = new VerAntesDeRetirarse(new Datos(dsl), new RetiroRepositorio(), Reloj.delSistema());
        return comoServicio(() -> ver.calcular(
                new EntradaRetiro(
                        t.participanteId(),
                        "",
                        java.time.OffsetDateTime.now(),
                        Dinero.de(aportado, Moneda.BOB),
                        Dinero.cero(Moneda.BOB),
                        Dinero.de(vencido, Moneda.BOB),
                        Dinero.cero(Moneda.BOB),
                        java.util.Optional.empty()),
                ContextoSesion.de(
                        quien, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()))));
    }

    /** estado / cupos que tiene / solicitudes de retiro. */
    private static String situacion(Turno t) {
        return uno(
                """
                SELECT p.estado || '/' || (SELECT count(*) FROM grupos.cupo c WHERE c.participante_id = p.id)
                       || '/' || (SELECT count(*) FROM grupos.solicitud_retiro s WHERE s.participante_id = p.id)
                  FROM grupos.participante p WHERE p.id = ?
                """,
                t.participanteId());
    }
}
