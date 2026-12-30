package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDeclaracion;
import bo.aportaya.garantia.aplicacion.CoberturaAutomatica;
import bo.aportaya.garantia.aplicacion.CoberturaAutomatica.CuotaImpaga;
import bo.aportaya.garantia.aplicacion.RecargoPorMoraAutomatico;
import bo.aportaya.garantia.aplicacion.RecargoPorMoraAutomatico.Resultado;
import bo.aportaya.garantia.infraestructura.CoberturaRepositorio;
import bo.aportaya.garantia.infraestructura.DeudaRepositorio;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.garantia.infraestructura.FondoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** F3.S3.M4 · recargo por mora automatico, a favor del perjudicado y anulable con contra-asiento. Datos SINTETICOS. */
class CURecargoPorMoraTest extends BaseDeGarantia {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private record Caso(
            UUID usuario, UUID participante, UUID grupo, UUID periodo, UUID obligacion, UUID registro, UUID fondo) {}

    private RecargoPorMoraAutomatico recargo() {
        return new RecargoPorMoraAutomatico(
                new Datos(dsl),
                new DeudaRepositorio(),
                new Outbox("garantia"),
                ParametrosSinteticos.parametros(),
                Reloj.delSistema());
    }

    private Caso casoConDeuda(boolean cubierto) {
        UUID usuario = fixtura.usuario();
        var e = fixtura.escenario(usuario);
        UUID fondo = fixtura.fondo(e.grupoId(), "1000.00");
        fixtura.aportarAlFondo(fondo, e.participanteId(), "1000.00", "1000.00");
        var registro = transaccion.execute(t -> expedienteCU.declarar(
                new EntradaDeclaracion(
                        "EXP-" + UUID.randomUUID().toString().substring(0, 8),
                        usuario,
                        e.participanteId(),
                        e.grupoId(),
                        e.periodoId(),
                        e.cupoId(),
                        e.obligacionId(),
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
                ComoElServicio.operador(contextoDe(fixtura.usuario()))));
        var c = new Caso(
                usuario,
                e.participanteId(),
                e.grupoId(),
                e.periodoId(),
                e.obligacionId(),
                registro.expedienteId(),
                fondo);
        if (cubierto) {
            var cobertura = new CoberturaAutomatica(
                    new Datos(dsl),
                    new FondoRepositorio(),
                    new CoberturaRepositorio(),
                    new ExpedienteRepositorio(),
                    firmeza,
                    new Outbox("garantia"),
                    Reloj.delSistema(),
                    30,
                    5);
            transaccion.execute(t -> cobertura.cubrir(new CuotaImpaga(
                    c.grupo(),
                    c.registro(),
                    c.obligacion(),
                    c.periodo(),
                    c.participante(),
                    c.usuario(),
                    Dinero.de("500.00", Moneda.BOB),
                    Reloj.delSistema().hoy().minusDays(1),
                    UUID.randomUUID())));
        }
        return c;
    }

    private Resultado aplicar(Caso c, LocalDate finDeGracia) {
        return transaccion.execute(
                t -> recargo().aplicar(c.registro(), Dinero.de("500.00", Moneda.BOB), finDeGracia, UUID.randomUUID()));
    }

    private Resultado anular(Caso c, UUID descargo) {
        return transaccion.execute(t -> recargo().anularPorDescargo(c.registro(), descargo, UUID.randomUUID()));
    }

    private BigDecimal saldoDeLaDeuda(Caso c) {
        return (BigDecimal) dslFixtura
                .fetchOne("SELECT saldo_actual FROM garantia.deuda_participante WHERE registro_id = ?", c.registro())
                .get(0);
    }

    private BigDecimal recargos(Caso c) {
        return (BigDecimal) dslFixtura
                .fetchOne(
                        "SELECT recargos_acumulados FROM garantia.deuda_participante WHERE registro_id = ?",
                        c.registro())
                .get(0);
    }

    private UUID descargo(Caso c, String estado) {
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO garantia.descargo_participante
                    (id, registro_id, participante_id, argumento, evidencias, estado, presentado_en)
                VALUES (?, ?, ?, 'Argumento sintetico', '[]'::jsonb, ?, now())
                """,
                id,
                c.registro(),
                c.participante(),
                estado);
        return id;
    }

    @Test
    @DisplayName(
            "correcto · vencida la gracia el recargo (6.25 = 1.25 % de 500.00) se suma a la deuda y sale el asiento D cuenta por cobrar / H fondo del grupo (D34), sin tocar el pozo ni cuentas de la empresa")
    void correcto() {
        var c = casoConDeuda(true);

        assertThat(aplicar(c, Reloj.delSistema().hoy().minusDays(1))).isEqualTo(Resultado.APLICADO);

        assertThat(recargos(c)).isEqualByComparingTo("6.25");
        assertThat(saldoDeLaDeuda(c)).isEqualByComparingTo("506.25");
        String payload = (String) dslFixtura
                .fetchOne(
                        "SELECT payload::text FROM garantia.evento_dominio WHERE tipo = 'garantia.recargo_aplicado' AND agregado_id = (SELECT id FROM garantia.deuda_participante WHERE registro_id = ?)",
                        c.registro())
                .get(0);
        assertThat(payload)
                .contains("CUENTA_POR_COBRAR_AL_MOROSO", "FONDO_DEL_GRUPO")
                .doesNotContain("POZO_DEL_GRUPO");
        // F1.L5 (D24): el asiento viaja con su origen (AJUSTE, identificado por la deuda) para que el mayor lo
        // registre.
        assertThat(payload).contains("\"origenTipo\": \"AJUSTE\"", "\"origenId\"");
        // D34: aplicar el recargo solo lo DEBE (cuenta por cobrar); el fondo recibe la plata cuando se COBRA
        // (IngresoAlFondo).
        assertThat(contar(
                        "SELECT count(*) FROM garantia.movimiento_fondo WHERE fondo_id = ? AND tipo = 'RECARGO_MORA'",
                        c.fondo()))
                .isZero();
    }

    @Test
    @DisplayName(
            "idempotencia y reversa · el recargo dos veces suma una; con descargo ACEPTADO se anula con el contra-asiento al reves y la deuda vuelve a 500.00; anular dos veces no repite")
    void idempotenciaYReversa() {
        var c = casoConDeuda(true);
        var ayer = Reloj.delSistema().hoy().minusDays(1);
        aplicar(c, ayer);

        assertThat(aplicar(c, ayer)).isEqualTo(Resultado.YA_APLICADO);
        assertThat(recargos(c)).isEqualByComparingTo("6.25");
        assertThat(contar(
                        "SELECT count(*) FROM garantia.evento_dominio WHERE tipo = 'garantia.recargo_aplicado' AND agregado_id = (SELECT id FROM garantia.deuda_participante WHERE registro_id = ?)",
                        c.registro()))
                .isEqualTo(1);

        UUID descargo = descargo(c, "ACEPTADO");
        assertThat(anular(c, descargo)).isEqualTo(Resultado.ANULADO);
        assertThat(recargos(c)).isEqualByComparingTo("0.00");
        assertThat(saldoDeLaDeuda(c)).isEqualByComparingTo("500.00");
        String payload = (String) dslFixtura
                .fetchOne(
                        "SELECT payload::text FROM garantia.evento_dominio WHERE tipo = 'garantia.recargo_anulado' AND agregado_id = (SELECT id FROM garantia.deuda_participante WHERE registro_id = ?)",
                        c.registro())
                .get(0);
        // Contra-asiento: D fondo del grupo / H cuenta por cobrar, por 6.25.
        assertThat(payload).contains("FONDO_DEL_GRUPO", "CUENTA_POR_COBRAR_AL_MOROSO", "6.25");
        // Anular otra vez no repite el contra-asiento: ya no hay recargo.
        assertThat(anular(c, descargo)).isEqualTo(Resultado.SIN_DEUDA);
        assertThat(contar(
                        "SELECT count(*) FROM garantia.evento_dominio WHERE tipo = 'garantia.recargo_anulado' AND agregado_id = (SELECT id FROM garantia.deuda_participante WHERE registro_id = ?)",
                        c.registro()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "invalido · gracia que no vencio, sin deuda todavia, descargo no aceptado o de otro expediente: no se aplica ni se anula")
    void invalido() {
        var c = casoConDeuda(true);
        assertThatThrownBy(() -> aplicar(c, Reloj.delSistema().hoy()))
                .isInstanceOf(ErrorDeDominio.class)
                .hasMessageContaining("todavia no hay recargo");
        assertThat(recargos(c)).isEqualByComparingTo("0.00");

        // Sin cobertura no hay deuda con el fondo: no se inventa una.
        var sinDeuda = casoConDeuda(false);
        assertThat(aplicar(sinDeuda, Reloj.delSistema().hoy().minusDays(1))).isEqualTo(Resultado.SIN_DEUDA);
        assertThat(contar(
                        "SELECT count(*) FROM garantia.deuda_participante WHERE registro_id = ?", sinDeuda.registro()))
                .isZero();

        // Anular con un descargo RECHAZADO, o con uno ACEPTADO de OTRO expediente, se rechaza y el recargo queda.
        aplicar(c, Reloj.delSistema().hoy().minusDays(1));
        UUID rechazado = descargo(c, "RECHAZADO");
        assertThatThrownBy(() -> transaccion.execute(
                        t -> recargo().anularPorDescargo(c.registro(), rechazado, UUID.randomUUID())))
                .isInstanceOf(ErrorDeNegocio.class);
        UUID ajeno = descargo(sinDeuda, "ACEPTADO");
        assertThatThrownBy(() ->
                        transaccion.execute(t -> recargo().anularPorDescargo(c.registro(), ajeno, UUID.randomUUID())))
                .isInstanceOf(ErrorDeNegocio.class);
        assertThat(recargos(c)).isEqualByComparingTo("6.25");
    }
}
