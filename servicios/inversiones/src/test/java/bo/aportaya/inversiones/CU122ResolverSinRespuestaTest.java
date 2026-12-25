package bo.aportaya.inversiones;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-122 · dos personas de Tesoreria cierran lo que el aliado no contesta. */
class CU122ResolverSinRespuestaTest extends BaseDeOrdenesSinRespuesta {

    private UUID orden;

    @BeforeEach
    void unDiaSinRespuesta() {
        orden = sinRespuesta();
        pasan(Duration.ofHours(24));
    }

    @Test
    @DisplayName(
            "Dada una orden con 24 horas sin respuesta · Cuando dos personas de Tesoreria la cierran como no invertida con el comprobante · Entonces se libera entera una sola vez y la persona lo ve")
    void noSeInvirtio() {
        UUID cierre = pedir(noInvertida(orden));
        assertThat(saldos()).as("pedir no mueve plata").isEqualTo("4000.00/1000.00/5000.00");

        assertThat(tesoreria.autorizar(cierre, autoriza).estado()).isEqualTo("APLICADA");
        assertThat(tesoreria.autorizar(cierre, autoriza).estado())
                .as("repetida")
                .isEqualTo("APLICADA");

        assertThat(saldos()).isEqualTo("5000.00/0.00/5000.00");
        assertThat(libro.veces("LIBERAR:" + orden)).isEqualTo(1);
        assertThat(inversiones()).isZero();
        var vista = cu122.ver(orden, ctx);
        assertThat(vista.estado()).isEqualTo("RECHAZADA");
        assertThat(vista.motivoRechazo()).isEqualTo("CERRADA_SIN_RESPUESTA_DEL_ALIADO");
    }

    @Test
    @DisplayName(
            "Dada una orden con 24 horas sin respuesta · Cuando dos personas de Tesoreria la cierran como confirmada con el comprobante · Entonces se cobra, y la inversion nace con los datos del comprobante")
    void siSeInvirtio() {
        libro.fallarEn("debitar", true);
        UUID cierre = pedir(confirmada(orden, "1000.00"));
        assertThat(tesoreria.autorizar(cierre, autoriza).estado()).isEqualTo("APLICADA");
        assertThat(estado(orden)).as("sin cobro no hay inversion").isEqualTo("POR_COBRAR");
        assertThat(inversiones()).isZero();

        libro.fallarEn("debitar", false);
        aplicador.reintentarPendientes(500, sistema());

        assertThat(estado(orden)).isEqualTo("CONFIRMADA");
        assertThat(saldos()).isEqualTo("4000.00/0.00/4000.00");
        assertThat(contar(
                        "select count(*)::int from inversiones.posicion_inversion where orden_inversion_id = ? and posicion_externa = ? and fecha_vencimiento = '2027-04-10'",
                        orden,
                        "POS-" + orden))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un cierre pedido · Cuando lo autoriza quien lo pidio · Entonces AP-CU122-10 y la plata sigue apartada, y la base tampoco lo acepta")
    void laMismaPersona() {
        UUID cierre = pedir(noInvertida(orden));
        assertThat(codigoDe(() -> tesoreria.autorizar(cierre, pide))).isEqualTo("AP-CU122-10");
        assertThat(codigoDe(() -> tesoreria.autorizar(cierre, sistema()))).isEqualTo("AP-CU122-10");
        assertThat(rechazaLaBase(
                        "update inversiones.resolucion_orden set estado = 'APLICADA', resuelta_por = solicitada_por, resuelta_en = now() where id = ?",
                        cierre))
                .contains("ck_resolucion_orden_cuatro_ojos");
        assertThat(rechazaLaBase("update inversiones.resolucion_orden set comprobante = 'OTRA' where id = ?", cierre))
                .contains("R-INV-12");
        assertThat(saldos()).isEqualTo("4000.00/1000.00/5000.00");
    }

    @Test
    @DisplayName(
            "Dado un cierre pedido como no invertida · Cuando el aliado contesta antes de autorizarlo · Entonces manda su respuesta y el pedido queda descartado")
    void elAliadoContestaAntes() {
        UUID perdida = orden(PRODUCTO_DPF, AliadoDoble.Modo.PERDIDA);
        pasan(Duration.ofHours(24));
        UUID cierre = pedir(noInvertida(perdida));
        aliado.modo(AliadoDoble.Modo.NORMAL);

        var r = tesoreria.autorizar(cierre, autoriza);

        assertThat(r.estado()).isEqualTo("DESCARTADA");
        assertThat(r.resueltaPor()).isEmpty();
        assertThat(estado(perdida)).isEqualTo("CONFIRMADA");
        assertThat(libro.veces("LIBERAR:" + perdida)).isZero();
        assertThat(inversiones()).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rechaza volver a mandar la orden al aliado mientras hay un cierre pedido; descartado, se vuelve a mandar")
    void noSeReenviaConUnCierrePedido() {
        UUID cierre = pedir(noInvertida(orden));
        aliado.modo(AliadoDoble.Modo.NORMAL);
        int envios = aliado.envios(orden);

        cu122.sincronizar(orden, ctx);
        assertThat(reloj.consultar(sistema())).isEqualTo(1);
        assertThat(aliado.envios(orden)).isEqualTo(envios);

        String motivo = "Se pidio sobre la orden equivocada";
        assertThat(tesoreria.descartar(cierre, motivo, autoriza).estado()).isEqualTo("DESCARTADA");
        assertThat(tesoreria.descartar(cierre, motivo, autoriza).estado()).isEqualTo("DESCARTADA");
        assertThat(codigoDe(() -> tesoreria.autorizar(cierre, autoriza))).isEqualTo("AP-CU122-09");
        assertThat(cu122.sincronizar(orden, ctx).estado()).isEqualTo("CONFIRMADA");
    }

    @Test
    @DisplayName(
            "Dada una orden liberada a mano · Cuando el aliado la confirma despues · Entonces queda como diferencia a la vista, sin cobrar ni confirmar nada")
    void confirmacionTardia() {
        // La otra orden no participa: que el trabajo no la tome.
        dslFixtura.execute(
                "update inversiones.orden_inversion set proxima_consulta = '2999-01-01Z' where id = ?", orden);
        UUID perdida = orden(PRODUCTO_DPF, AliadoDoble.Modo.PERDIDA);
        pasan(Duration.ofHours(24));
        tesoreria.autorizar(pedir(noInvertida(perdida)), autoriza);
        String antes = saldos();
        aliado.modo(AliadoDoble.Modo.NORMAL);
        pasan(Duration.ofHours(1));
        reloj.consultar(sistema());
        pasan(Duration.ofDays(3));
        assertThat(reloj.consultar(sistema()))
                .as("ya se supo, no se pregunta mas")
                .isZero();

        assertThat(saldos()).isEqualTo(antes);
        assertThat(estado(perdida)).isEqualTo("RECHAZADA");
        assertThat(inversiones()).isZero();
        var fila = listar().ordenes().stream()
                .filter(f -> f.ordenId().equals(perdida))
                .findFirst()
                .orElseThrow();
        assertThat(fila.cierre().orElseThrow().confirmadaTardeEn()).isPresent();
        assertThat(fila.seCierraAMano()).isFalse();
    }

    @Test
    @DisplayName(
            "rechaza cerrar antes de las 24 horas, sin orden, con datos que no coinciden, dos veces y lo ya resuelto")
    void rechazos() {
        UUID reciente = sinRespuesta();
        assertThat(codigoDe(() -> pedir(noInvertida(reciente)))).isEqualTo("AP-CU122-06");
        assertThat(codigoDe(() -> pedir(noInvertida(UUID.randomUUID())))).isEqualTo("AP-CU122-01");
        assertThat(codigoDe(() -> pedir(confirmada(orden, "999.99")))).isEqualTo("AP-CU122-02");
        assertThat(codigoDe(() -> tesoreria.autorizar(UUID.randomUUID(), autoriza)))
                .isEqualTo("AP-CU122-08");

        UUID cierre = pedir(noInvertida(orden));
        assertThat(codigoDe(() -> pedir(noInvertida(orden)))).isEqualTo("AP-CU122-07");
        tesoreria.autorizar(cierre, autoriza);
        assertThat(codigoDe(() -> pedir(noInvertida(orden)))).isEqualTo("AP-CU122-05");
        assertThat(codigoDe(() -> tesoreria.autorizar(cierre, deTesoreria()))).isEqualTo("AP-CU122-09");
        assertThat(codigoDe(() -> tesoreria.descartar(cierre, MOTIVO, pide))).isEqualTo("AP-CU122-09");
    }

    @Test
    @DisplayName(
            "rechaza liberar lo que el aliado dice haber tomado por otro importe; con sus datos corregidos, si se cobra")
    void otroImporte() {
        aliado.distorsionDeMonto("0.01");
        UUID mala = orden(PRODUCTO_DPF, AliadoDoble.Modo.PERDIDA);
        pasan(Duration.ofHours(24));
        aliado.modo(AliadoDoble.Modo.NORMAL);
        UUID libera = pedir(noInvertida(mala));
        assertThat(codigoDe(() -> tesoreria.autorizar(libera, autoriza))).isEqualTo("AP-CU122-02");
        assertThat(estado(mala)).isEqualTo("INCIERTA");
        tesoreria.descartar(libera, MOTIVO, pide);

        tesoreria.autorizar(pedir(confirmada(mala, "1000.00")), autoriza);
        assertThat(estado(mala)).isEqualTo("CONFIRMADA");
    }

    @Test
    @DisplayName(
            "reintento: la misma clave con el mismo pedido devuelve el mismo cierre; con otro contenido, AP-CU122-03")
    void mismaClave() {
        String clave = UUID.randomUUID().toString();
        var primero = tesoreria.solicitar(confirmada(orden, "1000.00"), clave, pide);
        assertThat(tesoreria
                        .solicitar(confirmada(orden, "1000.00"), clave, pide)
                        .id())
                .isEqualTo(primero.id());
        assertThat(codigoDe(() -> tesoreria.solicitar(noInvertida(orden), clave, pide)))
                .isEqualTo("AP-CU122-03");
        assertThat(codigoDe(() -> tesoreria.solicitar(confirmada(orden, "1000.00"), clave, autoriza)))
                .isEqualTo("AP-CU122-03");
    }

    @Test
    @DisplayName("concurrencia: se autoriza mientras el aliado confirma, y la orden termina de una sola forma")
    void aLaVezQueElAliado() {
        cuenta = UUID.randomUUID();
        conSaldo("20000.00");
        for (int i = 0; i < 8; i++) {
            UUID perdida = orden(PRODUCTO_DPF, AliadoDoble.Modo.PERDIDA);
            pasan(Duration.ofHours(24));
            UUID cierre = pedir(noInvertida(perdida));
            var persona = CompletableFuture.runAsync(
                    () -> Assertions.catchThrowable(() -> tesoreria.autorizar(cierre, autoriza)));
            var otra = CompletableFuture.runAsync(
                    () -> Assertions.catchThrowable(() -> tesoreria.autorizar(cierre, deTesoreria())));
            aliado.modo(AliadoDoble.Modo.NORMAL);
            var trabajo = CompletableFuture.runAsync(() -> cu122.sincronizar(perdida, ctx));
            Stream.of(persona, otra, trabajo).forEach(CompletableFuture::join);

            boolean cobrada = libro.clavesAplicadas().contains("DEBITAR:" + perdida);
            assertThat(libro.clavesAplicadas().contains("LIBERAR:" + perdida)).isEqualTo(!cobrada);
            assertThat(estado(perdida)).isEqualTo(cobrada ? "CONFIRMADA" : "RECHAZADA");
            aliado.modo(AliadoDoble.Modo.CAIDO);
        }
    }

    @Test
    @DisplayName("cuadre: la lista muestra lo que espera con su antiguedad, y cada titular deja su rastro de lectura")
    void listaConRastro() {
        pedir(noInvertida(orden));
        pasan(Duration.ofHours(6));

        var lista = listar();

        var fila = lista.ordenes().stream()
                .filter(f -> f.ordenId().equals(orden))
                .findFirst()
                .orElseThrow();
        assertThat(fila.horas()).isEqualTo(30);
        assertThat(fila.seCierraAMano()).isTrue();
        assertThat(fila.productoCodigo()).isEqualTo(PRODUCTO_DPF);
        assertThat(fila.cierre().orElseThrow().estado()).isEqualTo("SOLICITADA");
        assertThat(lista.total()).isGreaterThanOrEqualTo(1);
        assertThat(contar(
                        "select count(*)::int from comun.registro_acceso_datos where usuario_consultor_id = ? and usuario_afectado_id = ?",
                        pide.usuarioId(),
                        usuario))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("cuadre: el control cuenta las que pasan las 24 horas y las que se confirmaron tarde, y solo eso")
    void control() {
        // El control usa la hora de la base: se compara contra la misma cuenta hecha aparte.
        dslFixtura.execute(
                "update inversiones.orden_inversion set creada_en = now() - interval '25 hours' where id = ?", orden);
        int conLaVieja = contar("select aportes.fn_ops_ordenes_sin_respuesta(24)");
        dslFixtura.execute(
                "update inversiones.orden_inversion set creada_en = now() - interval '23 hours' where id = ?", orden);
        assertThat(contar("select aportes.fn_ops_ordenes_sin_respuesta(24)")).isEqualTo(conLaVieja - 1);
        assertThat(List.of(rechazaLaBase("set role svc_inversiones; select aportes.fn_ops_ordenes_sin_respuesta(24)")))
                .first()
                .asString()
                .contains("permission denied");
    }

    @Test
    @DisplayName("rechaza autorizar apenas se pidio: un envio que ya habia salido termina antes de liberar")
    void recienPedido() {
        UUID cierre = tesoreria
                .solicitar(noInvertida(orden), UUID.randomUUID().toString(), pide)
                .id();
        pasan(Duration.ofSeconds(59));
        assertThat(codigoDe(() -> tesoreria.autorizar(cierre, autoriza))).isEqualTo("AP-CU122-06");
        assertThat(saldos()).isEqualTo("4000.00/1000.00/5000.00");
        pasan(Duration.ofSeconds(1));
        assertThat(tesoreria.autorizar(cierre, autoriza).estado()).isEqualTo("APLICADA");
    }
}
