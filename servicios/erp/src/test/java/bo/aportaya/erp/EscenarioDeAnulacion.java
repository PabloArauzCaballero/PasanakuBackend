package bo.aportaya.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.erp.aplicacion.CU103FacturaDeProveedor.EntradaPago;
import bo.aportaya.erp.aplicacion.CU210AnularDocumento;
import bo.aportaya.erp.aplicacion.CU210AnularDocumento.Caso;
import bo.aportaya.erp.aplicacion.CU210AnularDocumento.EntradaAnulacion;
import bo.aportaya.erp.aplicacion.CU210AnularDocumento.Resultado;
import bo.aportaya.erp.aplicacion.CU210AnularDocumento.Tipo;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;

/** Lo que comparten las pruebas de CU-210: quien pide, quien confirma y como se anula. */
abstract class EscenarioDeAnulacion extends EscenarioDeFactura {

    protected final CU210AnularDocumento cu210 =
            new CU210AnularDocumento(new Datos(dsl), new Outbox("erp"), Reloj.delSistema());
    protected ContextoSesion pide;
    protected ContextoSesion confirma;

    @BeforeEach
    void personas() {
        pide = contextoDe(fixtura.usuario());
        confirma = contextoDe(fixtura.usuario());
    }

    protected void pedir(Tipo tipo, UUID documento, ContextoSesion quien) {
        Optional<Caso> caso =
                switch (tipo) {
                    case PAGO -> Optional.of(Caso.NUNCA_SALIO);
                    case COBRO -> Optional.of(Caso.NUNCA_ENTRO);
                    default -> Optional.empty();
                };
        transaccion.execute(t ->
                cu210.pedir(new EntradaAnulacion(tipo, documento, "Error de carga", caso, Optional.empty()), quien));
    }

    protected void resolver(Tipo tipo, UUID documento, Resultado resultado, ContextoSesion quien) {
        transaccion.executeWithoutResult(t -> cu210.resolver(tipo, documento, resultado, quien));
    }

    protected void anular(Tipo tipo, UUID documento) {
        pedir(tipo, documento, pide);
        resolver(tipo, documento, Resultado.CONFIRMADA, confirma);
    }

    protected EntradaPago pago(UUID factura, String monto) {
        return new EntradaPago(
                factura, new BigDecimal(monto), "BOB", "TRANSFERENCIA", comprobante(), UUID.randomUUID());
    }

    protected String pagar(EntradaPago pago) {
        return transaccion.execute(t -> facturaCU.pagar(pago, tesoreria)).estado();
    }

    protected UUID pagoDe(UUID factura) {
        return transaccion.execute(t -> cu210.pagosDe(factura, pide)).get(0).id();
    }

    protected static void rechaza(int numero, ThrowingCallable accion) {
        assertThatThrownBy(accion).isInstanceOf(ErrorDeNegocio.class).satisfies(e -> assertThat(
                        ((ErrorDeNegocio) e).codigo().valor())
                .isEqualTo("AP-CU210-%02d".formatted(numero)));
    }

    /** Lo que hace el ERP cuando el libro le avisa el asiento de un documento. */
    protected void enlazar(String origenTipo, UUID origenId, String hecho) {
        dslFixtura.execute(
                """
                INSERT INTO erp.enlace_asiento_documento (origen_tipo, origen_id, hecho, asiento_contable_id, enlazado_en)
                VALUES (?, ?, ?, ?, now())
                """,
                origenTipo,
                origenId,
                hecho,
                fixtura.asientoBorrador(idDelPeriodo(3), cargador.usuarioId()));
    }

    protected int anulados(UUID origen) {
        return contar(
                "SELECT count(*)::int FROM erp.evento_dominio WHERE tipo = 'erp.hecho_contable_anulado' AND agregado_id = ?",
                origen);
    }

    protected static void rechazaCon(String codigo, ThrowingCallable accion) {
        assertThatThrownBy(accion).isInstanceOf(ErrorDeNegocio.class).satisfies(e -> assertThat(
                        ((ErrorDeNegocio) e).codigo().valor())
                .isEqualTo(codigo));
    }
}
