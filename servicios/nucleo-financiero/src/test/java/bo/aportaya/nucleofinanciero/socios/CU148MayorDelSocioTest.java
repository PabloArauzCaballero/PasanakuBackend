package bo.aportaya.nucleofinanciero.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.EnCaminoAlBanco;
import bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion.EntradaReverso;
import bo.aportaya.nucleofinanciero.socios.aplicacion.AsentarEnElMayorLoDelSocio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.AsentarEnElMayorLoDelSocio.Resultado;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Decision B de Pablo, regla 91.6 completa sobre el mayor del socio: el pago al socio y el retiro se asientan por EVENTO
 * (outbox → consumidor contable), una sola vez, cuadrados, y la reversa de CU-14 deja su contra-asiento. PostgreSQL real.
 */
class CU148MayorDelSocioTest extends BaseDeMayorDelSocio {

    @Test
    @DisplayName(
            "Dada una venta a un socio de 120.00 BOB con comisión 5.35 y un retiro pagado de 300.00 BOB · Cuando el consumidor contable procesa los eventos de la bandeja, cada uno dos veces, y CU-14 reversa el retiro · Entonces cada hecho tiene un solo asiento cuadrado, el mayor cuadra con el libro y la reversa deja su contra-asiento")
    void flujoCompleto() {
        TARIFA.set(Optional.of(Dinero.de("5.35", Moneda.BOB)));
        UUID persona = usuario();
        UUID comprador = billetera(persona, "500.00");
        UUID pago = ventaLiberada(persona, comprador, socio, "120.00");

        // 1. ASIENTO del pago: el evento sale de la bandeja (outbox), no de la prueba.
        var evento = eventoDeBandeja(AsentarEnElMayorLoDelSocio.PAGO_AL_SOCIO, "transaccionId", pago);
        UUID e1 = UUID.randomUUID();
        var primero = consumir(e1, AsentarEnElMayorLoDelSocio.PAGO_AL_SOCIO, evento);
        assertThat(primero.resultado()).isEqualTo(Resultado.ASENTADO);
        String lineasDelPago = lineas(primero.asientoId().orElseThrow());
        assertThat(lineasDelPago).contains("USR DEBE 120.00", "2.3.02 HABER 114.65", "ING HABER 5.35");
        assertThat(lineasDelPago).endsWith("SUMA debe=120.00 haber=120.00");
        System.out.println(
                "ASIENTO PAGO AL SOCIO (BOB; redondeo: la comision se fija a 2 decimales HALF_EVEN y el aliado recibe"
                        + " precio - comision: no hay division, no queda residuo)" + lineasDelPago);

        // 2. IDEMPOTENCIA: el mismo evento dos veces, y el mismo hecho con otro event_id: un solo asiento.
        var otraVez = consumir(e1, AsentarEnElMayorLoDelSocio.PAGO_AL_SOCIO, evento);
        var otroId = consumir(UUID.randomUUID(), AsentarEnElMayorLoDelSocio.PAGO_AL_SOCIO, evento);
        assertThat(otraVez.resultado()).isEqualTo(Resultado.DUPLICADO);
        assertThat(otroId.resultado()).isEqualTo(Resultado.YA_ASENTADO);
        assertThat(asientosDe(pago)).isEqualTo(1);
        System.out.println(
                "IDEMPOTENCIA | mismo event_id -> " + otraVez.resultado() + " | otro event_id, mismo pago -> "
                        + otroId.resultado() + " | asientos del pago = " + asientosDe(pago));

        // 3. ASIENTO del retiro (CU-149 sobre CU-11, con la puerta del proveedor y la cuenta del negocio verificada).
        cuentaLista();
        UUID orden = retirar("300.00", UUID.randomUUID().toString()).salida().ordenRetiroId();
        EnCaminoAlBanco.dejar(dslFixtura, orden);
        UUID retiro =
                transaccion.execute(t -> retiroCU.confirmarPago(orden, sistema)).transaccionId();
        var delRetiro = consumir(
                UUID.randomUUID(),
                AsentarEnElMayorLoDelSocio.RETIRO_PAGADO,
                eventoDeBandeja(AsentarEnElMayorLoDelSocio.RETIRO_PAGADO, "transaccionId", retiro));
        assertThat(delRetiro.resultado()).isEqualTo(Resultado.ASENTADO);
        String lineasDelRetiro = lineas(delRetiro.asientoId().orElseThrow());
        assertThat(lineasDelRetiro).contains("2.3.02 DEBE 300.00", "PTE HABER 300.00");
        assertThat(lineasDelRetiro).endsWith("SUMA debe=300.00 haber=300.00");
        System.out.println("ASIENTO RETIRO DEL SOCIO" + lineasDelRetiro);

        // 4. CUADRE desde el mayor contra el libro de billetera, de ESAS dos transacciones.
        var consultaLibro =
                """
                SELECT COALESCE(SUM(CASE WHEN m.sentido = 'CREDITO' THEN m.monto ELSE -m.monto END), 0)
                  FROM nucleo_financiero.movimiento_billetera m
                  JOIN nucleo_financiero.cuenta_billetera c ON c.id = m.cuenta_billetera_id
                 WHERE c.tipo = 'SOCIO_COMERCIAL' AND m.transaccion_id IN (?, ?)
                """;
        var delLibro = decimal(consultaLibro, pago, retiro);
        var delMayor = movidoEnLaObligacion();
        assertThat(delLibro).isEqualByComparingTo("-185.35");
        assertThat(delMayor).isEqualByComparingTo(delLibro);
        System.out.println(
                "CUADRE | libro: " + consultaLibro.replaceAll("\\s+", " ").strip() + " -> " + delLibro
                        + " | mayor: SELECT COALESCE(SUM(haber - debe), 0) FROM nucleo_financiero.movimiento_contable WHERE"
                        + " cuenta_id = <cuenta del plan de la obligacion> -> " + delMayor
                        + " | esperado 114.65 - 300.00 = -185.35");

        // 5. REVERSA del retiro pagado con CU-14 real (cuatro ojos): el consumidor deja el CONTRA-ASIENTO.
        var cu = reversoCU();
        var solicitud = transaccion.execute(t -> cu.solicitar(
                new EntradaReverso(
                        "rev-" + UUID.randomUUID(),
                        retiro,
                        "ERROR_OPERATIVO",
                        "Retiro pagado a una cuenta equivocada del negocio, se devuelve el importe al socio"),
                cu.porComprobar(retiro, ComoElServicio.operador(contextoDe(usuario()))),
                ComoElServicio.operador(contextoDe(usuario()))));
        transaccion.execute(t -> cu.autorizar(
                solicitud.solicitudId(),
                cu.porComprobar(retiro, ComoElServicio.operador(contextoDe(usuario()))),
                ComoElServicio.operador(contextoDe(usuario()))));
        var evReversa = eventoDeBandeja(AsentarEnElMayorLoDelSocio.REVERSA, "transaccionOriginalId", retiro);
        var contra = consumir(UUID.randomUUID(), AsentarEnElMayorLoDelSocio.REVERSA, evReversa);
        assertThat(contra.resultado()).isEqualTo(Resultado.REVERSADO);
        String lineasContra = lineas(contra.asientoId().orElseThrow());
        assertThat(lineasContra).contains("2.3.02 HABER 300.00", "PTE DEBE 300.00");
        assertThat(movidoEnLaObligacion()).isEqualByComparingTo("114.65");
        assertThat(contar(
                        "SELECT count(*) FROM nucleo_financiero.asiento_contable WHERE asiento_reversa_id = ?",
                        delRetiro.asientoId().orElseThrow()))
                .isEqualTo(1);
        var repetida = consumir(UUID.randomUUID(), AsentarEnElMayorLoDelSocio.REVERSA, evReversa);
        assertThat(repetida.resultado()).isEqualTo(Resultado.YA_REVERSADO);
        System.out.println("CONTRA-ASIENTO (reversa del retiro)" + lineasContra + " | mayor de la obligacion vuelve a "
                + movidoEnLaObligacion() + " | repetir la reversa -> " + repetida.resultado());

        // R-BIL-53: ese reverso no se deshace. La billetera volveria a -300.00 y el mayor, no.
        UUID delReverso = UUID.fromString(evReversa.path("transaccionReversoId").asText());
        assertThatThrownBy(() -> transaccion.execute(t -> cu.solicitar(
                        new EntradaReverso(
                                "rev-" + UUID.randomUUID(),
                                delReverso,
                                "ERROR_OPERATIVO",
                                "El reverso del retiro se hizo por error y se quiere deshacer"),
                        cu.porComprobar(delReverso, ComoElServicio.operador(contextoDe(usuario()))),
                        ComoElServicio.operador(contextoDe(usuario())))))
                .hasMessageContaining("Un reverso no se deshace: registra la operacion de nuevo");
        assertThat(movidoEnLaObligacion()).isEqualByComparingTo("114.65");

        // 6. El mayor es append-only: ni UPDATE ni DELETE (regla 91.1.3), lo dice la base.
        UUID movimiento = dslFixtura
                .fetchOne(
                        "SELECT id FROM nucleo_financiero.movimiento_contable WHERE asiento_id = ? LIMIT 1",
                        delRetiro.asientoId().orElseThrow())
                .get(0, UUID.class);
        assertThatThrownBy(() -> dslFixtura.execute(
                        "UPDATE nucleo_financiero.movimiento_contable SET debe = debe + 1 WHERE id = ?", movimiento))
                .hasMessageContaining("append-only");
        assertThatThrownBy(() -> dslFixtura.execute(
                        "DELETE FROM nucleo_financiero.movimiento_contable WHERE id = ?", movimiento))
                .hasMessageContaining("append-only");
        System.out.println("APPEND-ONLY | UPDATE y DELETE sobre movimiento_contable rechazados por la base");
    }
}
