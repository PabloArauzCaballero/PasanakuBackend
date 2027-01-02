package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.entregas.aplicacion.CU18RegistrarCuentaDestino.EntradaRegistro;
import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.EntradaOrden;
import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.EntradaRespuesta;
import bo.aportaya.entregas.aplicacion.ReenviarEntregaRechazada;
import bo.aportaya.entregas.dominio.ReenvioDeEntrega.ConstanciaPedida;
import bo.aportaya.entregas.infraestructura.CuentaDestinoRepositorio;
import bo.aportaya.entregas.infraestructura.EntregaRepositorio;
import bo.aportaya.entregas.infraestructura.ReenvioRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-28 · aprobar un reenvio con la validacion REAL del segundo factor (acto EMITIR_DESEMBOLSO). */
class CU28ReenvioStepUpTest extends BaseDeStepUp {

    private static final String IP = "127.0.0.1";

    @Test
    @DisplayName(
            "Dado un pedido de reenvío · Cuando se aprueba sin segundo factor o con el de otra persona · Entonces no sale nada; con el propio sale la orden y la evidencia queda gastada")
    void segundoFactorReal() {
        Fondeada f = fondeada();
        ContextoSesion supervisor = operador();
        ContextoSesion tesoreria = operador();
        ContextoSesion aprueba = operador();
        comoServicio(() -> autorizarCU.autorizar(
                f.entregaId(),
                emisor.correcta(supervisor.usuarioId(), EmisorDeEvidenciaDeOperador.autorizar(f.entregaId())),
                supervisor));
        var vieja = comoServicio(() -> emitirCU.emitir(
                new EntradaOrden(
                        f.entregaId(),
                        f.proveedorId(),
                        f.cuentaId(),
                        "Entrega",
                        "original",
                        false,
                        emisor.correcta(tesoreria.usuarioId(), EmisorDeEvidenciaDeOperador.emitir(f.entregaId()))),
                tesoreria));
        comoServicio(() -> emitirCU.anotarRespuesta(
                new EntradaRespuesta(vieja.ordenId(), OffsetDateTime.now(), false, null, "CUENTA_CERRADA", "rechazada"),
                tesoreria));
        var caso = new ReenviarEntregaRechazada(
                new Datos(dsl),
                transaccion,
                new ReenvioRepositorio(),
                new EntregaRepositorio(),
                new CuentaDestinoRepositorio(),
                usuario -> false,
                emitirCU,
                Reloj.delSistema(),
                true);
        // La rechazada fue por la cuenta: quien cobra registra otra y la deja como principal.
        UUID beneficiario = dslFixtura
                .fetchOne("SELECT usuario_id FROM entregas.cuenta_bancaria_beneficiario WHERE id = ?", f.cuentaId())
                .get(0, UUID.class);
        UUID otra = comoServicio(() -> cuentaCU.registrar(
                        new EntradaRegistro(
                                "AHORRO",
                                "Otro Banco",
                                "5011122233",
                                "Rosa Condori",
                                "6123456",
                                "Rosa Condori",
                                "6123456",
                                "BOB"),
                        ContextoSesion.de(
                                beneficiario,
                                "PARTICIPANTE",
                                new Traza(UUID.randomUUID().toString()))))
                .cuentaId();
        fixtura.verificadaPorElVerificador(otra);
        dslFixtura.execute(
                "UPDATE entregas.cuenta_bancaria_beneficiario SET es_principal = false WHERE usuario_id = ?",
                beneficiario);
        dslFixtura.execute("UPDATE entregas.cuenta_bancaria_beneficiario SET es_principal = true WHERE id = ?", otra);
        dslFixtura.execute(
                "UPDATE entregas.cuenta_bancaria_beneficiario SET bloqueada_hasta = now() - interval '1 hour' WHERE id = ?",
                otra);
        var constancia = new ConstanciaPedida(
                vieja.ordenId(), "CONSTANCIA-PRUEBA-2", LocalDate.now(ZoneId.of("America/La_Paz")));
        var pedido = caso.pedir(vieja.ordenId(), List.of(constancia), IP, tesoreria)
                .pedido()
                .id();
        int gastadas = consumos(f.entregaId());

        for (String mala : new String[] {null, emisor.deOtro(EmisorDeEvidenciaDeOperador.emitir(f.entregaId()))}) {
            assertThatThrownBy(() -> caso.aprobar(vieja.ordenId(), pedido, otra, mala, aprueba))
                    .isInstanceOfSatisfying(
                            ErrorDeNegocio.class,
                            e -> assertThat(e.codigo().valor()).isEqualTo(mala == null ? "AP-CU28-10" : "AP-CU28-11"));
        }
        assertThat(consumos(f.entregaId())).isEqualTo(gastadas);
        assertThat(contar("SELECT count(*) FROM entregas.orden_desembolso WHERE entrega_id = ?", f.entregaId()))
                .isEqualTo(1);

        var aprobado = caso.aprobar(
                vieja.ordenId(),
                pedido,
                otra,
                emisor.correcta(aprueba.usuarioId(), EmisorDeEvidenciaDeOperador.emitir(f.entregaId())),
                aprueba);

        assertThat(aprobado.esNueva()).isTrue();
        assertThat(consumos(f.entregaId())).isEqualTo(gastadas + 1);
    }
}
