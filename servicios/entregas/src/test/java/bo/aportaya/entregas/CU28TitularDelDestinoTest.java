package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.entregas.aplicacion.CU18RegistrarCuentaDestino.EntradaRegistro;
import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.EntradaOrden;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * R10-01 (REV-10, BLOQUEANTE) · la orden de desembolso solo puede ir a una cuenta DEL BENEFICIARIO de la entrega,
 * con el ROL REAL {@code svc_entregas}. Antes, quien emitia elegia cualquier cuenta verificada (la suya). Ahora lo
 * decide el servidor (AP-CU28-12/13) y lo repite la base (R-DES-02, {@code fn_ent_usuario_beneficiario}).
 * La cesion del derecho (el comprador del titulo cobraba) se retiro con la subasta (D-L2-1, D27).
 */
class CU28TitularDelDestinoTest extends EscenarioDeDesembolso {

    /** Quien emite: Tesoreria (rol de operador), nunca el beneficiario. */
    private static ContextoSesion tesoreria() {
        return ContextoSesion.de(
                fixtura.usuario(),
                "BACKOFFICE",
                new bo.aportaya.plataforma.dominio.Traza(UUID.randomUUID().toString()));
    }

    private static <T> T comoServicio(Supplier<T> acto) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_entregas");
            return acto.get();
        });
    }

    /** Una cuenta verificada y utilizable de OTRA persona (el emisor). */
    private UUID cuentaPropiaVerificada(ContextoSesion de) {
        var cuenta = comoServicio(() -> cuentaCU.registrar(
                new EntradaRegistro(
                        "AHORRO",
                        "Banco de Prueba",
                        "4099887766",
                        "Emisor Sintetico",
                        "7000001",
                        "Emisor Sintetico",
                        "7000001",
                        "BOB"),
                de));
        fixtura.verificadaPorElVerificador(cuenta.cuentaId());
        fixtura.fueraDeEnfriamiento(cuenta.cuentaId());
        return cuenta.cuentaId();
    }

    private void rechaza(EntradaOrden orden, ContextoSesion emisor, String codigo) {
        assertThatThrownBy(() -> comoServicio(() -> desembolsoCU.emitir(orden, emisor)))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo(codigo));
    }

    private int ordenes(UUID entregaId) {
        return dslFixtura
                .fetchOne("SELECT count(*)::int FROM entregas.orden_desembolso WHERE entrega_id = ?", entregaId)
                .get(0, Integer.class);
    }

    @Test
    @DisplayName("rls · INVALIDO · el emisor manda el pozo a SU cuenta verificada: AP-CU28-12 y ninguna orden")
    void emisorNoDesviaASuCuenta() {
        Caso c = caso(true, true);
        ContextoSesion emisor = tesoreria();
        UUID suya = cuentaPropiaVerificada(emisor);

        rechaza(
                new EntradaOrden(c.entregaId(), c.proveedorId(), suya, "Entrega de turno 1", "r1001-a", false, null),
                emisor,
                "AP-CU28-12");
        assertThat(ordenes(c.entregaId())).isZero();
    }

    @Test
    @DisplayName("rls · CORRECTO · a la cuenta verificada del beneficiario: la orden sale por el neto")
    void aLaDelBeneficiario() {
        Caso c = caso(true, true);
        ContextoSesion emisor = tesoreria();

        var salida = comoServicio(() -> desembolsoCU.emitir(orden(c, "r1001-b"), emisor));

        assertThat(salida.esNueva()).isTrue();
        assertThat(ordenes(c.entregaId())).isEqualTo(1);
    }

    @Test
    @DisplayName("rls · LIMITE · grupos todavia no confirmo el usuario del titular: AP-CU28-13 (falla cerrado)")
    void titularSinConfirmar() {
        Caso c = caso(true, true);
        fixtura.sinUsuarioDelTitular(c.entregaId());

        rechaza(orden(c, "r1001-c"), tesoreria(), "AP-CU28-13");
        assertThat(ordenes(c.entregaId())).isZero();
    }

    @Test
    @DisplayName("rls · LIMITE · el titular de la replica ya no es el beneficiario de la entrega: AP-CU28-13")
    void titularCambio() {
        Caso c = caso(true, true);
        fixtura.otroTitularEnLaReplica(c.entregaId());

        rechaza(orden(c, "r1001-d"), tesoreria(), "AP-CU28-13");
    }

    @Test
    @DisplayName("rls · INVALIDO · aunque el servidor fallara, la BASE rechaza la orden a una cuenta ajena (R-DES-02)")
    void laBaseLoImpide() {
        Caso c = caso(true, true);
        UUID ajena = cuentaPropiaVerificada(contextoDe(fixtura.usuario()));

        assertThatThrownBy(() -> comoServicio(() -> dsl.execute(
                        """
                        INSERT INTO entregas.orden_desembolso
                            (entrega_id, proveedor_id, cuenta_destino_id, monto, moneda, estado, glosa,
                             clave_idempotencia)
                        VALUES (?, ?, ?, 6000.00, 'BOB', 'CREADA', 'Entrega de turno 1', 'r1001-e')""",
                        c.entregaId(),
                        c.proveedorId(),
                        ajena)))
                .hasMessageContaining("R-DES-02")
                .hasMessageContaining("no es del beneficiario");
        assertThat(ordenes(c.entregaId())).isZero();
    }
}
