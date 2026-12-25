package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.entregas.aplicacion.CU18ListarCuentasPorVerificar;
import bo.aportaya.entregas.aplicacion.CU18ListarCuentasPorVerificar.Pagina;
import bo.aportaya.entregas.dominio.CuentaEnEspera;
import bo.aportaya.entregas.infraestructura.CuentasPorVerificarRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-18 · la cola de cuentas destino por verificar, con el ROL REAL {@code svc_entregas} sobre la base real. La base la
 * comparten otras pruebas: cada una mira solo sus cuentas dentro de la cola entera.
 */
class CU18CuentasPorVerificarTest extends BaseDeVerificacionPorOperador {

    private final CU18ListarCuentasPorVerificar cola =
            new CU18ListarCuentasPorVerificar(new Datos(dsl), new CuentasPorVerificarRepositorio(), Reloj.delSistema());

    private Pagina pagina(int limite, OffsetDateTime fecha, UUID id, ContextoSesion quien) {
        return comoServicio(() -> cola.pagina(limite, fecha, id, "127.0.0.1", quien));
    }

    /** La cola completa, de a {@code limite}: recorre los cursores como lo hace la pantalla. */
    private List<CuentaEnEspera> entera(int limite, ContextoSesion quien) {
        var filas = new ArrayList<CuentaEnEspera>();
        Pagina p = pagina(limite, null, null, quien);
        filas.addAll(p.filas());
        while (p.proximoId() != null) {
            p = pagina(limite, p.proximoFecha(), p.proximoId(), quien);
            filas.addAll(p.filas());
        }
        return filas;
    }

    private static CuentaEnEspera de(List<CuentaEnEspera> filas, Cuenta c) {
        return filas.stream()
                .filter(f -> f.cuentaId().equals(c.cuentaId()))
                .findFirst()
                .orElseThrow();
    }

    private void esperaDesde(Cuenta c, String fecha) {
        dslFixtura.execute(
                "UPDATE entregas.cuenta_bancaria_beneficiario SET en_espera_desde = ?::timestamptz WHERE id = ?",
                fecha,
                c.cuentaId());
    }

    @Test
    @DisplayName("rls · con svc_entregas el operador ve la cuenta recien registrada, enmascarada, con desde cuando"
            + " espera, y puede decidirla")
    void registradaApareceEnLaCola() {
        Cuenta c = pendiente();

        CuentaEnEspera f = de(entera(100, operador()), c);

        assertThat(f.estado()).isEqualTo("PENDIENTE");
        assertThat(f.numeroEnmascarado()).endsWith("6677").doesNotContain("4055566677");
        assertThat(f.titularNombre()).isEqualTo("Titular Sintetico");
        assertThat(f.entidadFinanciera()).isEqualTo("Banco");
        assertThat(f.moneda()).isEqualTo("BOB");
        assertThat(f.enEsperaDesde()).isNotNull();
        assertThat(f.motivoNoPuedeDecidir()).isNull();
    }

    @Test
    @DisplayName("rls · de a una por pagina salen todas una sola vez: primero las que no tienen fecha y despues"
            + " la que mas espera")
    void ordenYCursorConFechasNulas() {
        Cuenta reciente = pendiente();
        Cuenta vieja = pendiente();
        Cuenta sinFechaA = pendiente();
        Cuenta sinFechaB = pendiente();
        esperaDesde(vieja, "2020-01-01T00:00:00Z");
        esperaDesde(sinFechaA, null);
        esperaDesde(sinFechaB, null);
        var mias = List.of(reciente.cuentaId(), vieja.cuentaId(), sinFechaA.cuentaId(), sinFechaB.cuentaId());

        var filas = entera(1, operador());

        assertThat(filas).extracting(CuentaEnEspera::cuentaId).doesNotHaveDuplicates();
        var orden = filas.stream()
                .map(CuentaEnEspera::cuentaId)
                .filter(mias::contains)
                .toList();
        assertThat(orden).hasSize(4);
        assertThat(orden.subList(0, 2)).containsExactlyInAnyOrder(sinFechaA.cuentaId(), sinFechaB.cuentaId());
        assertThat(orden.subList(2, 4)).containsExactly(vieja.cuentaId(), reciente.cuentaId());
    }

    @Test
    @DisplayName(
            "rechaza · la cuenta propia sale con el motivo TITULAR y la que uno rechazo con LA_RECHAZO; otro operador"
                    + " si puede")
    void diceQuienNoPuedeDecidir() {
        Cuenta c = pendiente();
        ContextoSesion titularQueOpera = ContextoSesion.de(
                c.titularId(), "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
        assertThat(de(entera(100, titularQueOpera), c).motivoNoPuedeDecidir()).isEqualTo("TITULAR");

        ContextoSesion a = operador();
        decidir(c.cuentaId(), "RECHAZADA", evidencia(a, c.cuentaId()), "cola-" + c.cuentaId(), a);
        assertThat(entera(100, a)).extracting(CuentaEnEspera::cuentaId).doesNotContain(c.cuentaId());

        dslFixtura.execute(
                "UPDATE entregas.cuenta_bancaria_beneficiario SET en_espera_desde = '2020-01-01Z' WHERE id = ?",
                c.cuentaId());
        assertThat(reRegistrar(c)).isEqualTo("EN_REVISION");
        CuentaEnEspera paraA = de(entera(100, a), c);
        assertThat(paraA.motivoNoPuedeDecidir()).isEqualTo("LA_RECHAZO");
        // La espera cuenta desde el pedido de revision, no desde el registro.
        assertThat(paraA.enEsperaDesde()).isAfter(OffsetDateTime.parse("2026-01-01T00:00:00Z"));
        assertThat(de(entera(100, operador()), c).motivoNoPuedeDecidir()).isNull();
    }

    @Test
    @DisplayName("Dada una cuenta por verificar · Cuando un operador abre la cola · Entonces queda una fila de lectura"
            + " por titular mostrado, sin el número ni el nombre")
    void dejaRastroDeLaLectura() {
        Cuenta c = pendiente();
        ContextoSesion op = operador();

        entera(100, op);

        assertThat(contar(
                        """
                        SELECT count(*) FROM comun.registro_acceso_datos
                         WHERE usuario_consultor_id = ? AND usuario_afectado_id = ? AND tipo_dato = 'CUENTA_BANCARIA'
                           AND justificacion NOT LIKE '%6677%' AND justificacion NOT LIKE '%Sintetico%'""",
                        op.usuarioId(), c.titularId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza · quien no es operador recibe AP-CU18-11 y un cursor a medias AP-CU18-17, sin dejar rastro")
    void sinSesionDeOperadorNoSeLee() {
        Cuenta c = pendiente();
        ContextoSesion participante = contextoDe(c.titularId());
        falla(() -> pagina(10, null, null, participante), "AP-CU18-11");

        ContextoSesion op = operador();
        falla(() -> pagina(10, OffsetDateTime.parse("2026-01-01T00:00:00Z"), null, op), "AP-CU18-17");
        assertThat(contar(
                        "SELECT count(*) FROM comun.registro_acceso_datos WHERE usuario_consultor_id IN (?, ?)",
                        op.usuarioId(),
                        participante.usuarioId()))
                .isZero();
    }
}
