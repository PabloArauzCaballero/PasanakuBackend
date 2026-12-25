package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.notificaciones.aplicacion.AdaptadoresConectados;
import bo.aportaya.notificaciones.aplicacion.GobernarProveedores;
import bo.aportaya.notificaciones.aplicacion.GobernarProveedores.Pedido;
import bo.aportaya.notificaciones.dominio.GobiernoDeProveedor.Accion;
import bo.aportaya.notificaciones.dominio.GobiernoDeProveedor.Cambio;
import bo.aportaya.notificaciones.dominio.GobiernoDeProveedor.Estado;
import bo.aportaya.notificaciones.infraestructura.CambioDeProveedorRepositorio;
import bo.aportaya.notificaciones.infraestructura.EvidenciaDeStepUpJwt;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * E6 · R-NOT-05: cambiar un proveedor de mensajería pide dos personas y dos segundos factores. Contra PostgreSQL real; la
 * evidencia la firma un doble declarado de identidad.
 */
class CU83CambioDeProveedorTest extends BaseDeNotificaciones {

    private static final EmisorDeEvidenciaDeOperador IDENTIDAD = new EmisorDeEvidenciaDeOperador();

    private final GobernarProveedores gobierno = gobierno(true);

    /** {@code simuladorAdmitido}: true en local y test; false en producción. */
    private GobernarProveedores gobierno(boolean simuladorAdmitido) {
        return new GobernarProveedores(
                new Datos(dsl),
                new CambioDeProveedorRepositorio(),
                new EvidenciaDeStepUpJwt(IDENTIDAD.decodificador(), "aportaya-notificaciones"),
                new AdaptadoresConectados("simulado", false, "simulado", simuladorAdmitido),
                Reloj.delSistema());
    }

    private final ContextoSesion ana = operador();
    private final ContextoSesion beto = operador();
    private UUID proveedor;
    private String codigo;

    private static ContextoSesion operador() {
        return ContextoSesion.de(
                UUID.randomUUID(), "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
    }

    @BeforeEach
    void sembrar() {
        codigo = "PRV_" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        proveedor = nuevo(codigo, "SMS");
    }

    private static UUID nuevo(String codigo, String canales) {
        return dslFixtura
                .fetchOne(
                        """
                        INSERT INTO notificaciones.proveedor_mensajeria (codigo, nombre, canales_soportados, url_base,
                          referencia_credenciales, limite_mensajes_por_segundo, prioridad, activo, salud_porcentaje)
                        VALUES (?, 'Sintetico', ?, 'https://proveedor.invalid', 'SECRETO_DE_PRUEBA', 1, 50, true, 100)
                        RETURNING id
                        """,
                        codigo,
                        canales)
                .get("id", UUID.class);
    }

    @AfterEach
    void limpiar() {
        dslFixtura.execute("ALTER TABLE notificaciones.evidencia_step_up_mensajeria DISABLE TRIGGER USER");
        dslFixtura.execute("DELETE FROM notificaciones.evidencia_step_up_mensajeria");
        dslFixtura.execute("ALTER TABLE notificaciones.evidencia_step_up_mensajeria ENABLE TRIGGER USER");
        dslFixtura.execute("ALTER TABLE notificaciones.cambio_proveedor DISABLE TRIGGER USER");
        dslFixtura.execute("DELETE FROM notificaciones.cambio_proveedor");
        dslFixtura.execute("ALTER TABLE notificaciones.cambio_proveedor ENABLE TRIGGER USER");
        dslFixtura.execute("DELETE FROM notificaciones.proveedor_mensajeria WHERE codigo LIKE 'PRV\\_%'");
        fixtura.limpiar();
    }

    private Cambio proponer(ContextoSesion quien, Accion accion, Integer prioridad, String evidencia, UUID clave) {
        return transaccion.execute(t -> gobierno.proponer(
                new Pedido(proveedor, accion, prioridad, " Mantenimiento del operador ", evidencia), clave, quien));
    }

    private Cambio proponer(ContextoSesion quien, Accion accion, Integer prioridad) {
        return proponer(quien, accion, prioridad, IDENTIDAD.correcta(quien.usuarioId(), proveedor), UUID.randomUUID());
    }

    private Cambio aprobar(ContextoSesion quien, UUID cambio) {
        return aprobar(quien, cambio, IDENTIDAD.correcta(quien.usuarioId(), cambio));
    }

    private Cambio aprobar(ContextoSesion quien, UUID cambio, String evidencia) {
        return transaccion.execute(t -> gobierno.aprobar(cambio, evidencia, quien));
    }

    private Object deLaBase(String columna) {
        return dslFixtura
                .fetchOne("SELECT activo, prioridad FROM notificaciones.proveedor_mensajeria WHERE id = ?", proveedor)
                .get(columna);
    }

    private static void rechaza(String esperado, ThrowingCallable acto) {
        assertThatThrownBy(acto)
                .extracting(e -> ((ErrorDeNegocio) e).codigo().valor())
                .isEqualTo(esperado);
    }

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
        rechaza("AP-CU83-13", () -> transaccion.execute(t -> gobierno.rechazar(c.id(), "no va", ana)));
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
        for (String mala : List.of(
                "",
                "no-es-un-jwt",
                IDENTIDAD.vencida(a, proveedor),
                IDENTIDAD.deOtraClave(a, proveedor),
                IDENTIDAD.correcta(beto.usuarioId(), proveedor),
                IDENTIDAD.correcta(a, UUID.randomUUID()),
                IDENTIDAD.con(a, proveedor, Map.of("aud", "aportaya-entregas")),
                IDENTIDAD.con(a, proveedor, Map.of("iss", "otro")),
                IDENTIDAD.con(a, proveedor, Map.of("proposito", "RETIRO")),
                IDENTIDAD.con(a, proveedor, Map.of("acr", "pwd")),
                IDENTIDAD.con(a, proveedor, Map.of("acto", "EDITAR_ROL")),
                IDENTIDAD.con(a, proveedor, Map.of("jti", "no-es-uuid")),
                IDENTIDAD.con(a, proveedor, Map.of("monto", "1.00", "moneda", "BOB")))) {
            rechaza("AP-CU83-16", () -> proponer(ana, Accion.APAGAR, null, mala, UUID.randomUUID()));
        }
        assertThat(contar("SELECT count(*) FROM notificaciones.cambio_proveedor"))
                .isZero();
    }

    @Test
    @DisplayName("rechaza: la evidencia de proponer no aprueba, y una ya usada no sirve otra vez (AP-CU83-16)")
    void evidenciaDeUnSoloUso() {
        String usada = IDENTIDAD.correcta(ana.usuarioId(), proveedor);
        Cambio c = proponer(ana, Accion.APAGAR, null, usada, UUID.randomUUID());

        rechaza("AP-CU83-16", () -> aprobar(beto, c.id(), IDENTIDAD.correcta(beto.usuarioId(), proveedor)));
        transaccion.execute(t -> gobierno.rechazar(c.id(), "no hace falta", beto));
        rechaza("AP-CU83-16", () -> proponer(ana, Accion.APAGAR, null, usada, UUID.randomUUID()));
        assertThat(contar("SELECT count(*) FROM notificaciones.cambio_proveedor"))
                .as("el pedido con la evidencia repetida se deshizo entero")
                .isEqualTo(1);
    }

    @Test
    @DisplayName("reintento: el mismo pedido dos veces con la misma clave deja un solo cambio y devuelve el mismo")
    void reintento() {
        UUID clave = UUID.randomUUID();
        String e = IDENTIDAD.correcta(ana.usuarioId(), proveedor);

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

        Cambio r = transaccion.execute(t -> gobierno.rechazar(c.id(), " No es el momento ", beto));

        assertThat(r.estado()).isEqualTo(Estado.RECHAZADO);
        assertThat(r.motivoRechazo()).isEqualTo("No es el momento");
        assertThat(deLaBase("activo")).isEqualTo(true);
        rechaza("AP-CU83-14", () -> aprobar(beto, c.id()));
        List<Cambio> historial = transaccion.execute(t -> gobierno.ultimos(20, beto));
        assertThat(historial).hasSize(1);
    }

    @Test
    @DisplayName("rechaza: la misma clave con otro pedido o de otra persona es AP-CU83-18, y no devuelve lo ajeno")
    void claveDeOtroPedido() {
        UUID clave = UUID.randomUUID();
        proponer(ana, Accion.APAGAR, null, IDENTIDAD.correcta(ana.usuarioId(), proveedor), clave);

        rechaza(
                "AP-CU83-18",
                () -> proponer(ana, Accion.PRIORIDAD, 2, IDENTIDAD.correcta(ana.usuarioId(), proveedor), clave));
        rechaza(
                "AP-CU83-18",
                () -> proponer(beto, Accion.APAGAR, null, IDENTIDAD.correcta(beto.usuarioId(), proveedor), clave));
        assertThat(contar("SELECT count(*) FROM notificaciones.cambio_proveedor"))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rechaza: fuera de local y test no se propone ni se aprueba encender un simulador (AP-CU83-17); apagarlo sí")
    void simuladorEnProduccion() {
        dslFixtura.execute("UPDATE notificaciones.proveedor_mensajeria SET activo = false WHERE id = ?", proveedor);
        var produccion = gobierno(false);
        var pedido = new Pedido(
                proveedor, Accion.ENCENDER, null, "Encender el canal", IDENTIDAD.correcta(ana.usuarioId(), proveedor));
        rechaza("AP-CU83-17", () -> transaccion.execute(t -> produccion.proponer(pedido, UUID.randomUUID(), ana)));

        Cambio deAntes = proponer(ana, Accion.ENCENDER, null);
        rechaza(
                "AP-CU83-17",
                () -> transaccion.execute(t ->
                        produccion.aprobar(deAntes.id(), IDENTIDAD.correcta(beto.usuarioId(), deAntes.id()), beto)));
        assertThat(deLaBase("activo")).isEqualTo(false);
    }

    @Test
    @DisplayName(
            "rechaza: R-NOT-05, el registro no se reescribe, no nace resuelto, no se borra y una vez resuelto no cambia")
    void registroSellado() {
        Cambio c = proponer(ana, Accion.APAGAR, null);
        for (String reescritura : List.of(
                "UPDATE notificaciones.cambio_proveedor SET motivo = 'reescrito por otro' WHERE id = ?",
                "UPDATE notificaciones.cambio_proveedor SET propuesto_por = gen_random_uuid() WHERE id = ?",
                "UPDATE notificaciones.cambio_proveedor SET accion = 'ENCENDER' WHERE id = ?",
                "DELETE FROM notificaciones.cambio_proveedor WHERE id = ?")) {
            assertThat(rechazaLaBase(reescritura, c.id())).isNotEmpty();
        }
        assertThat(rechazaLaBase(
                        """
                        INSERT INTO notificaciones.cambio_proveedor (proveedor_id, accion, prioridad_anterior, motivo, estado,
                          propuesto_por, propuesto_en, revisado_por, revisado_en, clave_idempotencia)
                        VALUES (?, 'APAGAR', 1, 'nacido aprobado', 'APLICADO', gen_random_uuid(), now(), gen_random_uuid(), now(),
                          gen_random_uuid())
                        """,
                        proveedor))
                .contains("nace PENDIENTE");
        aprobar(beto, c.id());
        assertThat(rechazaLaBase("UPDATE notificaciones.cambio_proveedor SET revisado_en = now() WHERE id = ?", c.id()))
                .contains("sellado");
        assertThat(deLaBase("activo")).isEqualTo(false);
    }
}
