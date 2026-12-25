package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.cumplimiento.aplicacion.AvisarSaldoMaximoSuperado;
import bo.aportaya.cumplimiento.aplicacion.AvisarSaldoMaximoSuperado.Aviso;
import bo.aportaya.cumplimiento.aplicacion.AvisarSaldoMaximoSuperado.Resultado;
import bo.aportaya.cumplimiento.infraestructura.MonitoreoLftRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import java.util.UUID;
import org.jooq.DSLContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 92 · el aviso de una billetera por encima de su maximo levanta una alerta para revisar, una sola vez. */
class SaldoMaximoSuperadoRepositorioTest extends BaseDeCumplimiento {

    private static final String CODIGO = "SINT-SALDO-MAXIMO";
    private final AvisarSaldoMaximoSuperado avisar = new AvisarSaldoMaximoSuperado(
            new Datos(dsl), transaccion, new MonitoreoLftRepositorio(), Reloj.delSistema());
    private UUID titular;

    @BeforeEach
    void regla() {
        titular = fixtura.usuario();
        encenderRegla(dslFixtura);
    }

    /** La unica regla de este tipo encendida es la sintetica. */
    static UUID encenderRegla(DSLContext dslFixtura) {
        dslFixtura.execute(
                "UPDATE cumplimiento.regla_monitoreo_lft SET activa = false WHERE expresion ->> 'tipo' = 'saldo_maximo_superado'");
        dslFixtura.execute(
                """
                INSERT INTO cumplimiento.regla_monitoreo_lft
                    (codigo, tipologia, descripcion, expresion, ventana_evaluacion, severidad, accion_automatica,
                     fuente_normativa, activa, vigente_desde)
                VALUES (?, 'Saldo', 'Sintetica', '{"tipo": "saldo_maximo_superado"}'::jsonb, '1 dia', 'MEDIA', 'SOLO_ALERTAR',
                        'Control interno', true, now() - interval '1 day')
                ON CONFLICT (codigo) DO UPDATE SET activa = true
                """,
                CODIGO);
        return dslFixtura
                .fetchOne("SELECT id FROM cumplimiento.regla_monitoreo_lft WHERE codigo = ?", CODIGO)
                .get(0, UUID.class);
    }

    @AfterEach
    void apagar() {
        dslFixtura.execute("UPDATE cumplimiento.regla_monitoreo_lft SET activa = false WHERE codigo = ?", CODIGO);
    }

    private Aviso aviso(UUID evento, UUID transaccionId) {
        return new Aviso(evento, UUID.randomUUID(), titular, UUID.randomUUID(), transaccionId);
    }

    private Resultado recibir(Aviso aviso) {
        return avisar.recibir(aviso);
    }

    private int alertas() {
        return contar("SELECT count(*)::int FROM cumplimiento.alerta_monitoreo_lft WHERE usuario_id = ?", titular);
    }

    @Test
    @DisplayName(
            "correcto y duplicado: una alerta abierta sin importe; el mismo evento, u otro de la misma carga, no suma")
    void unaSola() {
        UUID evento = UUID.randomUUID();
        UUID carga = UUID.randomUUID();
        assertThat(recibir(aviso(evento, carga))).isEqualTo(Resultado.ALERTA_LEVANTADA);
        assertThat(recibir(aviso(evento, carga))).isEqualTo(Resultado.DUPLICADO);
        assertThat(recibir(aviso(UUID.randomUUID(), carga))).isEqualTo(Resultado.YA_ESTABA);
        assertThat(alertas()).isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM cumplimiento.alerta_monitoreo_lft WHERE usuario_id = ? AND estado = 'ABIERTA' AND severidad = 'MEDIA' AND monto_involucrado = 0",
                        titular))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("limite: con la regla apagada por Cumplimiento el aviso se da por recibido y no levanta nada")
    void reglaApagada() {
        apagar();
        assertThat(recibir(aviso(UUID.randomUUID(), UUID.randomUUID()))).isEqualTo(Resultado.REGLA_APAGADA);
        assertThat(alertas()).isZero();
    }

    @Test
    @DisplayName("reserva: levantar la alerta no emite ningun evento ni aviso a la persona")
    void noSeAvisa() {
        int antes = contar("SELECT count(*)::int FROM cumplimiento.evento_dominio");
        recibir(aviso(UUID.randomUUID(), UUID.randomUUID()));
        assertThat(contar("SELECT count(*)::int FROM cumplimiento.evento_dominio"))
                .isEqualTo(antes);
    }
}
