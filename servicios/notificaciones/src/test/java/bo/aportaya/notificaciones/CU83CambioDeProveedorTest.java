package bo.aportaya.notificaciones;

import static bo.aportaya.notificaciones.dominio.GobiernoDeProveedor.recursoDelPedido;
import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.notificaciones.dominio.GobiernoDeProveedor.Accion;
import bo.aportaya.notificaciones.dominio.GobiernoDeProveedor.Cambio;
import bo.aportaya.notificaciones.dominio.GobiernoDeProveedor.Estado;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * E6 · R-NOT-05: cambiar un proveedor de mensajería pide dos personas y dos segundos factores. Contra PostgreSQL real; la
 * evidencia la firma un doble declarado de identidad.
 */
class CU83CambioDeProveedorTest extends BaseDeCambiosDeProveedor {

    @Test
    @DisplayName(
            "Dado un proveedor encendido · Cuando una persona propone apagarlo y otra lo aprueba · Entonces se apaga recién al aprobar y queda quién y por qué")
    void apagarConDosPersonas() {
        Cambio c = proponer(ana, Accion.APAGAR, null);
        assertThat(c.estado()).isEqualTo(Estado.PENDIENTE);
        assertThat(c.motivo()).isEqualTo("Mantenimiento del operador");
        assertThat(deLaBase("activo")).isEqualTo(true);

        Cambio aplicado = aprobar(beto, c.id());

        assertThat(aplicado.estado()).isEqualTo(Estado.APLICADO);
        assertThat(aplicado.revisadoEn()).isNotNull();
        assertThat(deLaBase("activo")).isEqualTo(false);
        assertThat(contar(
                        "SELECT count(*) FROM notificaciones.evidencia_step_up_mensajeria WHERE cambio_id = ?", c.id()))
                .isEqualTo(2);
    }

    @Test
    @DisplayName(
            "Dado un cambio de prioridad aprobado · Cuando se consulta el proveedor · Entonces tiene la prioridad nueva y el cambio guarda la anterior")
    void prioridad() {
        Cambio c = proponer(ana, Accion.PRIORIDAD, 1);
        assertThat(c.prioridadAnterior()).isEqualTo(50);

        aprobar(beto, c.id());

        assertThat(((Number) deLaBase("prioridad")).intValue()).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rechaza: R-NOT-05, quien propuso no aprueba ni rechaza lo suyo (AP-CU83-13), y la base tampoco lo deja")
    void nadieApruebaLoSuyo() {
        Cambio c = proponer(ana, Accion.APAGAR, null);

        rechaza("AP-CU83-13", () -> aprobar(ana, c.id()));
        rechaza("AP-CU83-13", () -> COMO_SERVICIO.execute(t -> gobierno.rechazar(c.id(), "no va", ana)));
        assertThat(rechazaLaBase(
                        """
                        UPDATE notificaciones.cambio_proveedor
                           SET estado = 'APLICADO', revisado_por = propuesto_por, revisado_en = now()
                         WHERE id = ?
                        """,
                        c.id()))
                .contains("ck_cambio_proveedor_cuatro_ojos");
        assertThat(deLaBase("activo")).isEqualTo(true);
    }

    @Test
    @DisplayName(
            "rechaza: sin evidencia, vencida, de otra clave, de otra persona, de otro servicio, de otro acto, de otro recurso o con monto es AP-CU83-16 y no deja nada")
    void segundoFactorInvalido() {
        UUID a = ana.usuarioId();
        UUID apagar = recursoDelPedido(proveedor, Accion.APAGAR, null);
        for (String mala : List.of(
                "",
                "no-es-un-jwt",
                IDENTIDAD.vencida(a, apagar),
                IDENTIDAD.deOtraClave(a, apagar),
                IDENTIDAD.correcta(beto.usuarioId(), apagar),
                IDENTIDAD.correcta(a, UUID.randomUUID()),
                IDENTIDAD.con(a, apagar, Map.of("aud", "aportaya-entregas")),
                IDENTIDAD.con(a, apagar, Map.of("iss", "otro")),
                IDENTIDAD.con(a, apagar, Map.of("proposito", "RETIRO")),
                IDENTIDAD.con(a, apagar, Map.of("acr", "pwd")),
                IDENTIDAD.con(a, apagar, Map.of("acto", "EDITAR_ROL")),
                IDENTIDAD.con(a, apagar, Map.of("jti", "no-es-uuid")),
                IDENTIDAD.con(a, apagar, Map.of("monto", "1.00", "moneda", "BOB")))) {
            rechaza("AP-CU83-16", () -> proponer(ana, Accion.APAGAR, null, mala, UUID.randomUUID()));
        }
        assertThat(contar("SELECT count(*) FROM notificaciones.cambio_proveedor"))
                .isZero();
    }

    @Test
    @DisplayName("rechaza: la evidencia de proponer no aprueba, y una ya usada no sirve otra vez (AP-CU83-16)")
    void evidenciaDeUnSoloUso() {
        String usada = firma(ana, Accion.APAGAR, null);
        Cambio c = proponer(ana, Accion.APAGAR, null, usada, UUID.randomUUID());

        rechaza("AP-CU83-16", () -> aprobar(beto, c.id(), firma(beto, Accion.APAGAR, null)));
        COMO_SERVICIO.execute(t -> gobierno.rechazar(c.id(), "no hace falta", beto));
        rechaza("AP-CU83-16", () -> proponer(ana, Accion.APAGAR, null, usada, UUID.randomUUID()));
        assertThat(contar("SELECT count(*) FROM notificaciones.cambio_proveedor"))
                .as("el pedido con la evidencia repetida se deshizo entero")
                .isEqualTo(1);
    }

    @Test
    @DisplayName("reintento: el mismo pedido dos veces con la misma clave deja un solo cambio y devuelve el mismo")
    void reintento() {
        UUID clave = UUID.randomUUID();
        String e = firma(ana, Accion.APAGAR, null);

        assertThat(proponer(ana, Accion.APAGAR, null, e, clave).id())
                .isEqualTo(proponer(ana, Accion.APAGAR, null, e, clave).id());
        assertThat(contar("SELECT count(*) FROM notificaciones.cambio_proveedor"))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza: un segundo cambio con otro pendiente es AP-CU83-12; pedir lo que ya está es AP-CU83-11")
    void unoPorVez() {
        rechaza("AP-CU83-11", () -> proponer(ana, Accion.ENCENDER, null));
        rechaza("AP-CU83-11", () -> proponer(ana, Accion.PRIORIDAD, 50));
        proponer(ana, Accion.APAGAR, null);
        rechaza("AP-CU83-12", () -> proponer(beto, Accion.PRIORIDAD, 2));
    }

    @Test
    @DisplayName(
            "rechaza: la bandeja de la app y el encendido de Gmail no se tocan desde acá; prioridad de más o de menos tampoco (AP-CU83-10)")
    void loQueNoSeGobierna() {
        rechaza("AP-CU83-10", () -> proponer(ana, Accion.APAGAR, 3));
        rechaza("AP-CU83-10", () -> proponer(ana, Accion.PRIORIDAD, null));
        proveedor = nuevo(codigo + "_B", "IN_APP");
        rechaza("AP-CU83-10", () -> proponer(ana, Accion.APAGAR, null));
        rechaza("AP-CU83-10", () -> proponer(ana, Accion.PRIORIDAD, 9));
        proveedor = UUID.randomUUID();
        rechaza("AP-CU83-09", () -> proponer(ana, Accion.APAGAR, null));
    }

    @Test
    @DisplayName(
            "Dado un proveedor cambiado después de la propuesta · Cuando otra persona aprueba · Entonces recibe AP-CU83-15, el cambio sigue pendiente y la evidencia no se gastó")
    void obsoleto() {
        Cambio c = proponer(ana, Accion.PRIORIDAD, 1);
        dslFixtura.execute("UPDATE notificaciones.proveedor_mensajeria SET prioridad = 7 WHERE id = ?", proveedor);

        rechaza("AP-CU83-15", () -> aprobar(beto, c.id()));

        assertThat(((Number) deLaBase("prioridad")).intValue()).isEqualTo(7);
        assertThat(dslFixtura.fetchValue("SELECT estado FROM notificaciones.cambio_proveedor WHERE id = ?", c.id()))
                .isEqualTo("PENDIENTE");
        assertThat(contar("SELECT count(*) FROM notificaciones.evidencia_step_up_mensajeria"))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("concurrencia: dos personas aprueban a la vez; gana una y la otra recibe AP-CU83-14")
    void dosAprobacionesALaVez() throws Exception {
        Cambio c = proponer(ana, Accion.APAGAR, null);
        ContextoSesion caro = operador();
        var largada = new CountDownLatch(1);
        try (var hilos = Executors.newFixedThreadPool(2)) {
            Callable<String> uno = () -> intento(largada, beto, c.id());
            Callable<String> dos = () -> intento(largada, caro, c.id());
            var a = hilos.submit(uno);
            var b = hilos.submit(dos);
            largada.countDown();
            assertThat(List.of(a.get(), b.get())).containsExactlyInAnyOrder("APLICADO", "AP-CU83-14");
        }
        assertThat(deLaBase("activo")).isEqualTo(false);
    }

    private String intento(CountDownLatch largada, ContextoSesion quien, UUID cambio) throws InterruptedException {
        largada.await();
        try {
            return aprobar(quien, cambio).estado().name();
        } catch (ErrorDeNegocio e) {
            return e.codigo().valor();
        }
    }

    @Test
    @DisplayName("rechazar deja el motivo y no toca el proveedor; volver a resolverlo es AP-CU83-14")
    void rechazar() {
        Cambio c = proponer(ana, Accion.APAGAR, null);

        Cambio r = COMO_SERVICIO.execute(t -> gobierno.rechazar(c.id(), " No es el momento ", beto));

        assertThat(r.estado()).isEqualTo(Estado.RECHAZADO);
        assertThat(r.motivoRechazo()).isEqualTo("No es el momento");
        assertThat(deLaBase("activo")).isEqualTo(true);
        rechaza("AP-CU83-14", () -> aprobar(beto, c.id()));
        List<Cambio> historial = COMO_SERVICIO.execute(t -> gobierno.ultimos(20, beto));
        assertThat(historial).hasSize(1);
    }
}
