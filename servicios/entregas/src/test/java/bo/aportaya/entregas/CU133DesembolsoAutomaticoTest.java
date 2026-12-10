package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.entregas.aplicacion.CU18RegistrarCuentaDestino.EntradaRegistro;
import bo.aportaya.entregas.aplicacion.DesembolsoAutomatico;
import bo.aportaya.entregas.aplicacion.DesembolsoAutomatico.Resultado;
import bo.aportaya.entregas.infraestructura.CuentaDestinoRepositorio;
import bo.aportaya.entregas.infraestructura.EntregaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H3.S2.M1 · del pozo completo a la orden de desembolso SIN pasos humanos, contra PostgreSQL real. El fondeo sigue siendo el de
 * siempre ({@code entregaFondeada}); aca se prueba lo que viene despues: el proceso autoriza, otro proceso emite, y ninguna regla
 * de negocio se salta. El proveedor de desembolso es un DOBLE declarado (D30) y {@code aportes} es el doble de
 * {@link BaseDeEntregas} (regla 65): el resultado vale contra esos dobles.
 *
 * <p>Tres niveles: correcto (autoriza y emite, sin persona), limite (repetirlo no duplica; cuenta en enfriamiento, sin cuenta
 * verificada, medida vigente y proveedor sin configurar ESPERAN y no fuerzan nada) e invalido (una persona no puede usar la
 * autorizacion automatica).
 */
class CU133DesembolsoAutomaticoTest extends EscenarioDeDesembolso {

    private final AtomicBoolean medidaVigente = new AtomicBoolean(false);

    private DesembolsoAutomatico automatico(UUID proveedor) {
        return new DesembolsoAutomatico(
                entregaCU,
                desembolsoCU,
                usuario -> medidaVigente.get(),
                new Datos(dsl),
                new EntregaRepositorio(),
                new CuentaDestinoRepositorio(),
                transaccion,
                proveedor == null ? "" : proveedor.toString());
    }

    /** Una entrega con el pozo fondeado y la cuenta del beneficiario verificada (y fuera de enfriamiento si se pide), SIN autorizar. */
    private record Fondeada(UUID usuario, UUID entregaId, UUID cuentaId, UUID proveedorId) {}

    private Fondeada fondeada(boolean cuentaVerificada, boolean fueraDeEnfriamiento) {
        UUID usuario = fixtura.usuario();
        ContextoSesion ctx = contextoDe(usuario);
        var escenario = fixtura.escenario(usuario);
        var cuenta = transaccion.execute(t -> cuentaCU.registrar(
                new EntradaRegistro(
                        "AHORRO", "Banco de Prueba", "4012345678", NOMBRE, DOCUMENTO, NOMBRE, DOCUMENTO, "BOB"),
                ctx));
        if (cuentaVerificada) {
            fixtura.verificadaPorElVerificador(cuenta.cuentaId());
            dsl.execute(
                    "UPDATE entregas.cuenta_bancaria_beneficiario SET es_principal = true WHERE id = ?",
                    cuenta.cuentaId());
            if (fueraDeEnfriamiento) {
                dsl.execute(
                        "UPDATE entregas.cuenta_bancaria_beneficiario SET bloqueada_hasta = now() - interval '1 hour' WHERE id = ?",
                        cuenta.cuentaId());
            }
        }
        UUID entregaId = entregaFondeada(escenario, "TRANSFERENCIA_BANCARIA", ctx);
        return new Fondeada(usuario, entregaId, cuenta.cuentaId(), fixtura.proveedor());
    }

    private Resultado disparar(Fondeada f, UUID proveedor) {
        return automatico(proveedor).disparar(f.entregaId(), UUID.randomUUID().toString());
    }

    private int ordenes(UUID entregaId) {
        return contar("SELECT count(*)::int FROM entregas.orden_desembolso WHERE entrega_id = ?", entregaId);
    }

    private String estado(UUID entregaId) {
        return dsl.fetchValue("SELECT estado FROM entregas.entrega_fondo WHERE id = ?", entregaId)
                .toString();
    }

    @Test
    @DisplayName(
            "correcto: con el pozo fondeado y la cuenta verificada el sistema autoriza y emite la orden, sin ninguna persona")
    void autorizaYEmite() {
        var f = fondeada(true, true);
        assertThat(ordenes(f.entregaId())).isZero();

        assertThat(disparar(f, f.proveedorId())).isEqualTo(Resultado.EMITIDA);

        assertThat(ordenes(f.entregaId())).isEqualTo(1);
        var entrega = dsl.fetchOne(
                "SELECT estado, autorizada_por, ejecutada_por FROM entregas.entrega_fondo WHERE id = ?", f.entregaId());
        assertThat(entrega.get(0)).isEqualTo("AUTORIZADA");
        // Sin persona: ni autorizador ni emisor (las columnas admiten NULL y ck_entrega_segregacion lo acepta), y el
        // historial lo dice.
        assertThat(entrega.get(1, UUID.class)).isNull();
        assertThat(entrega.get(2, UUID.class)).isNull();
        assertThat(dsl.fetchValue(
                        "SELECT motivo FROM entregas.historial_estado_entrega WHERE entrega_id = ? AND estado_nuevo = 'AUTORIZADA'",
                        f.entregaId()))
                .asString()
                .contains("proceso automatico");
        assertThat(contar(
                        "SELECT count(*)::int FROM entregas.orden_desembolso WHERE entrega_id = ? AND cuenta_destino_id = ? AND proveedor_id = ?",
                        f.entregaId(),
                        f.cuentaId(),
                        f.proveedorId()))
                .isEqualTo(1);
        System.out.println("DESEMBOLSO AUTOMATICO | entrega=" + f.entregaId()
                + " | estado=AUTORIZADA | ordenes=1 | autorizada_por=" + entrega.get(1) + " | ejecutada_por="
                + entrega.get(2) + " (NULL = el sistema)");
    }

    @Test
    @DisplayName("limite: repetir el disparo no duplica la orden ni la autorizacion")
    void idempotente() {
        var f = fondeada(true, true);

        assertThat(disparar(f, f.proveedorId())).isEqualTo(Resultado.EMITIDA);
        assertThat(disparar(f, f.proveedorId())).isEqualTo(Resultado.EMITIDA);

        assertThat(ordenes(f.entregaId())).isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM entregas.historial_estado_entrega WHERE entrega_id = ? AND estado_nuevo = 'AUTORIZADA'",
                        f.entregaId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "limite: cuenta en enfriamiento, sin cuenta verificada, medida vigente o proveedor sin configurar ESPERAN: no se fuerza nada")
    void esperaSinForzar() {
        var enfriamiento = fondeada(true, false);
        assertThat(disparar(enfriamiento, enfriamiento.proveedorId())).isEqualTo(Resultado.ESPERA);
        assertThat(ordenes(enfriamiento.entregaId())).isZero();

        var sinCuenta = fondeada(false, false);
        assertThat(disparar(sinCuenta, sinCuenta.proveedorId())).isEqualTo(Resultado.ESPERA_CUENTA);
        assertThat(ordenes(sinCuenta.entregaId())).isZero();
        assertThat(estado(sinCuenta.entregaId())).isNotEqualTo("AUTORIZADA");

        var conMedida = fondeada(true, true);
        medidaVigente.set(true);
        assertThat(disparar(conMedida, conMedida.proveedorId())).isEqualTo(Resultado.ESPERA);
        medidaVigente.set(false);
        assertThat(ordenes(conMedida.entregaId())).isZero();
        // Cuando la medida se levanta, el siguiente paso de la saga emite la orden.
        assertThat(disparar(conMedida, conMedida.proveedorId())).isEqualTo(Resultado.EMITIDA);

        var sinProveedor = fondeada(true, true);
        assertThat(disparar(sinProveedor, null)).isEqualTo(Resultado.ESPERA_PROVEEDOR);
        assertThat(ordenes(sinProveedor.entregaId())).isZero();
    }

    @Test
    @DisplayName(
            "invalido: una persona (operador o participante) no puede usar la autorizacion automatica, y una entrega inexistente se rechaza")
    void soloElProceso() {
        var f = fondeada(true, true);
        ContextoSesion operador = deOperador();
        assertThatThrownBy(() -> transaccion.execute(t -> entregaCU.autorizarSola(f.entregaId(), operador)))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(
                        x -> assertThat(((ErrorDeNegocio) x).codigo().valor()).isEqualTo("AP-CU22-22"));
        assertThat(estado(f.entregaId())).isNotEqualTo("AUTORIZADA");

        var proceso = ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
        assertThatThrownBy(() -> transaccion.execute(t -> entregaCU.autorizarSola(UUID.randomUUID(), proceso)))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(
                        x -> assertThat(((ErrorDeNegocio) x).codigo().valor()).isEqualTo("AP-CU22-03"));
    }
}
