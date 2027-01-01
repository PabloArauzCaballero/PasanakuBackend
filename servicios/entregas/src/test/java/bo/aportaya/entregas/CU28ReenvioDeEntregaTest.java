package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.SalidaOrden;
import bo.aportaya.entregas.dominio.ReenvioDeEntrega.ConstanciaPedida;
import bo.aportaya.entregas.dominio.ReenvioDeEntrega.Impedimento;
import bo.aportaya.entregas.infraestructura.ReenvioRepositorio;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-28 · R-DES-11 · volver a enviar una orden que el banco rechazo. El proveedor es el DOBLE declarado (regla 65). */
class CU28ReenvioDeEntregaTest extends BaseDeReenvio {

    @Test
    @DisplayName(
            "Dada una orden rechazada por el banco · Cuando una persona la pide con la constancia y otra la aprueba · Entonces sale una sola orden nueva, con un solo asiento que cuadra al acreditarse")
    void pedirYAprobar() {
        Caso c = caso(true, true);
        SalidaOrden vieja = rechazada(c);
        UUID pedido = pedido(vieja.ordenId());

        var aprobado = encendido().aprobar(vieja.ordenId(), pedido, destino(vieja.ordenId()), FIRMA, aprueba);

        assertThat(aprobado.esNueva()).isTrue();
        assertThat(aprobado.estado()).isEqualTo("ENVIADA_A_PROVEEDOR");
        assertThat(ordenes(c.entregaId())).isEqualTo(2);
        assertThat(asientos(c.entregaId())).isEmpty();
        pago(aprobado.ordenId(), "PAGO-REENVIO-1");
        String monto = valor("SELECT monto::text FROM entregas.orden_desembolso WHERE id = ?", aprobado.ordenId());
        assertThat(asientos(c.entregaId()))
                .containsExactly(
                        "DESEMBOLSO_CONFIRMADO debe=0.00 haber=" + monto, "POZO_GRUPO debe=" + monto + " haber=0.00");
        // El cuadre: lo que debe es lo que haber, y es el neto de la entrega.
        var cuadre = dslFixtura.fetchOne(
                """
                SELECT sum((p->>'debe')::numeric), sum((p->>'haber')::numeric), max(f.monto_neto_a_entregar)
                  FROM entregas.evento_dominio e
                  CROSS JOIN LATERAL jsonb_array_elements(e.payload->'asiento'->'partidas') p
                  JOIN entregas.entrega_fondo f ON f.id::text = e.payload->>'entregaId'
                 WHERE e.tipo = 'entregas.desembolso_acreditado' AND f.id = ?""",
                c.entregaId());
        assertThat(cuadre.get(0, BigDecimal.class))
                .isEqualByComparingTo(cuadre.get(1, BigDecimal.class))
                .isEqualByComparingTo(cuadre.get(2, BigDecimal.class));
        assertThat(estadoEntrega(c)).isEqualTo("ENTREGADA");
        assertThat(valor(
                        """
                        SELECT concat_ws('|', constancia_referencia, constancia_fecha, constancia_cargada_por,
                               reenvio_aprobado_por, reenvio_orden)
                          FROM entregas.orden_desembolso WHERE id = ?""",
                        vieja.ordenId()))
                .isEqualTo(String.join(
                        "|",
                        REFERENCIA,
                        hoy().toString(),
                        pide.usuarioId().toString(),
                        aprueba.usuarioId().toString(),
                        aprobado.ordenId().toString()));
    }

    /** La escritura sola tampoco aprueba sobre un pago informado, aunque nadie hubiera tomado el candado. */
    @Test
    @DisplayName(
            "Dada una orden rechazada con un pago informado · Cuando se intenta escribir la aprobación · Entonces no se escribe")
    void laEscrituraNoApruebaConPagoInformado() {
        Caso c = caso(true, true);
        SalidaOrden vieja = rechazada(c);
        UUID pedido = pedido(vieja.ordenId());
        dslFixtura.execute(
                "UPDATE entregas.orden_desembolso SET referencia_proveedor = 'PAGO-SUELTO-1' WHERE id = ?",
                vieja.ordenId());

        boolean escrita = new ReenvioRepositorio()
                .aprobar(
                        dslFixtura,
                        vieja.ordenId(),
                        pedido,
                        aprueba.usuarioId(),
                        vieja.ordenId(),
                        OffsetDateTime.now());

        assertThat(escrita).isFalse();
    }

    @Test
    @DisplayName(
            "Dado un pedido de reenvío · Cuando lo aprueba quien lo pidió, o se escribe así en la base · Entonces se rechaza con AP-CU28-33 y R-DES-11")
    void quienPideNoAprueba() {
        Caso c = caso(true, true);
        SalidaOrden vieja = rechazada(c);
        UUID pedido = pedido(vieja.ordenId());

        assertThat(codigoDe(() -> encendido().aprobar(vieja.ordenId(), pedido, destino(vieja.ordenId()), FIRMA, pide)))
                .isEqualTo("AP-CU28-33");
        assertThatThrownBy(() -> dslFixtura.execute(
                        """
                        UPDATE entregas.orden_desembolso
                           SET reenvio_aprobado_por = reenvio_pedido_por, reenvio_aprobado_en = now(), reenvio_orden = id
                         WHERE id = ?""",
                        vieja.ordenId()))
                .hasMessageContaining("ck_orden_desembolso_reenvio");
        assertThat(ordenes(c.entregaId())).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dada una orden rechazada · Cuando se pide sin la constancia del banco, con una fecha futura o de otra orden · Entonces se rechaza con AP-CU28-31 y no queda pedido")
    void sinConstancia() {
        Caso c = caso(true, true);
        SalidaOrden vieja = rechazada(c);
        UUID id = vieja.ordenId();

        for (var mala : List.of(
                List.<ConstanciaPedida>of(),
                List.of(new ConstanciaPedida(id, "  ", hoy())),
                List.of(new ConstanciaPedida(id, REFERENCIA, hoy().plusDays(1))),
                List.of(new ConstanciaPedida(id, REFERENCIA, hoy().minusDays(1))),
                List.of(new ConstanciaPedida(UUID.randomUUID(), REFERENCIA, hoy())),
                List.of(constancia(id).get(0), constancia(id).get(0)))) {
            assertThat(codigoDe(() -> encendido().pedir(id, mala, IP, pide))).isEqualTo("AP-CU28-31");
        }
        assertThat(contar(
                        """
                        SELECT count(reenvio_pedido)::int + count(constancia_referencia)::int
                          FROM entregas.orden_desembolso WHERE id = ?""",
                        id))
                .isZero();
    }

    @Test
    @DisplayName(
            "Dado el interruptor apagado · Cuando se consulta, se pide o se aprueba · Entonces dice REENVIO_APAGADO, rechaza con AP-CU28-30 y no escribe nada")
    void apagado() {
        Caso c = caso(true, true);
        SalidaOrden vieja = rechazada(c);
        var apagado = reenvio(desembolsoCU, false);

        assertThat(apagado.consultar(vieja.ordenId(), IP, pide).impedimento()).isEqualTo(Impedimento.REENVIO_APAGADO);
        assertThat(codigoDe(() -> apagado.pedir(vieja.ordenId(), constancia(vieja.ordenId()), IP, pide)))
                .isEqualTo("AP-CU28-30");
        UUID pedido = pedido(vieja.ordenId());
        assertThat(codigoDe(() -> apagado.aprobar(vieja.ordenId(), pedido, destino(vieja.ordenId()), FIRMA, aprueba)))
                .isEqualTo("AP-CU28-30");
        assertThat(ordenes(c.entregaId())).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un reenvío · Cuando quien actúa no es operador, falta el segundo factor o el pedido no es el que se miró · Entonces se rechaza con AP-CU28-14, AP-CU28-10 o AP-CU28-34")
    void rechazosDeQuienAprueba() {
        Caso c = caso(true, true);
        SalidaOrden vieja = rechazada(c);
        UUID primero = pedido(vieja.ordenId());
        ContextoSesion participante = c.ctx();

        assertThat(codigoDe(() -> encendido().consultar(vieja.ordenId(), IP, participante)))
                .isEqualTo("AP-CU28-14");
        assertThat(codigoDe(() ->
                        encendido().aprobar(vieja.ordenId(), primero, destino(vieja.ordenId()), FIRMA, participante)))
                .isEqualTo("AP-CU28-14");
        assertThat(codigoDe(
                        () -> encendido().aprobar(vieja.ordenId(), primero, destino(vieja.ordenId()), null, aprueba)))
                .isEqualTo("AP-CU28-10");
        assertThat(codigoDe(
                        () -> encendido().aprobar(vieja.ordenId(), primero, destino(vieja.ordenId()), "  ", aprueba)))
                .isEqualTo("AP-CU28-10");

        // Repetir el mismo pedido no lo cambia; uno corregido lo reemplaza y el viejo ya no se aprueba.
        assertThat(pedido(vieja.ordenId())).isEqualTo(primero);
        encendido()
                .pedir(vieja.ordenId(), List.of(new ConstanciaPedida(vieja.ordenId(), "OTRA-REF-2", hoy())), IP, pide);
        assertThat(codigoDe(
                        () -> encendido().aprobar(vieja.ordenId(), primero, destino(vieja.ordenId()), FIRMA, aprueba)))
                .isEqualTo("AP-CU28-34");
        assertThat(ordenes(c.entregaId())).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un reenvío aprobado · Cuando el mismo botón llega otra vez · Entonces devuelve la misma orden y no sale una segunda")
    void duplicado() {
        Caso c = caso(true, true);
        SalidaOrden vieja = rechazada(c);
        UUID pedido = pedido(vieja.ordenId());
        var primera = encendido().aprobar(vieja.ordenId(), pedido, destino(vieja.ordenId()), FIRMA, aprueba);

        var repetida = encendido().aprobar(vieja.ordenId(), pedido, destino(vieja.ordenId()), null, aprueba);

        assertThat(repetida.esNueva()).isFalse();
        assertThat(repetida.ordenId()).isEqualTo(primera.ordenId());
        assertThat(ordenes(c.entregaId())).isEqualTo(2);
        assertThat(codigoDe(() ->
                        encendido().aprobar(vieja.ordenId(), pedido, destino(vieja.ordenId()), FIRMA, deOperador())))
                .isEqualTo("AP-CU28-34");
        assertThat(encendido().consultar(vieja.ordenId(), IP, pide).impedimento())
                .isEqualTo(Impedimento.YA_ENVIADA);
        assertThat(codigoDe(() -> encendido().pedir(vieja.ordenId(), constancia(vieja.ordenId()), IP, pide)))
                .isEqualTo("AP-CU28-32");
    }

    @Test
    @DisplayName(
            "Dada una orden nueva también rechazada · Cuando se la vuelve a pedir · Entonces solo la nueva necesita constancia y sale una tercera")
    void segundoRechazo() {
        Caso c = caso(true, true);
        SalidaOrden vieja = rechazada(c);
        var segunda =
                encendido().aprobar(vieja.ordenId(), pedido(vieja.ordenId()), destino(vieja.ordenId()), FIRMA, aprueba);
        contesta(segunda.ordenId(), "CUENTA_CERRADA");
        otraCuenta(c, "6011223344");

        var estado = encendido().consultar(segunda.ordenId(), IP, pide);
        assertThat(estado.impedimento()).isNull();
        assertThat(estado.porDocumentar()).extracting(o -> o.id()).containsExactly(segunda.ordenId());
        var tercera = encendido()
                .aprobar(segunda.ordenId(), pedido(segunda.ordenId()), destino(segunda.ordenId()), FIRMA, aprueba);

        assertThat(tercera.esNueva()).isTrue();
        assertThat(ordenes(c.entregaId())).isEqualTo(3);
    }
}
