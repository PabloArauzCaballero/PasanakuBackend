package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import bo.aportaya.identidad.aplicacion.CU09RecuperarConAyuda;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-09 §4b · lo que impide abusar del pedido sin sesion, y lo que pasa con las fotos y el autenticador. */
class CU09CuidadosDeAsistidaTest extends BaseDeRecuperacionAsistida {

    @Test
    @DisplayName("rechaza · mas subidas que el tope del pedido no llegan al almacen, y la reemplazada se da de baja")
    void topeDeSubidas() {
        Pedido p = correoConfirmado(TelefonosDePrueba.unico());
        for (int i = 0; i < 5; i++) {
            ayuda.subirFoto(p.id(), p.credencial(), "SELFIE", foto(), origen());
        }
        for (int i = 0; i < 3; i++) {
            rechaza("AP-CU09-15", () -> ayuda.subirFoto(p.id(), p.credencial(), "SELFIE", foto(), origen()));
        }
        verify(almacen, times(5)).guardar(any(), any(), any());
        verify(almacen, times(4)).marcarDeBaja(any(), any());
    }

    @Test
    @DisplayName("concurrencia: veinte subidas a la vez guardan solo las del tope")
    void subidasALaVez() throws Exception {
        Pedido p = correoConfirmado(TelefonosDePrueba.unico());
        var largada = new CyclicBarrier(20);
        Callable<Boolean> subir = () -> {
            largada.await();
            try {
                ayuda.subirFoto(p.id(), p.credencial(), "ANVERSO", foto(), origen());
                return true;
            } catch (ErrorDeNegocio tope) {
                return false;
            }
        };
        try (var hilos = Executors.newFixedThreadPool(20)) {
            var r = hilos.invokeAll(java.util.Collections.nCopies(20, subir));
            int entraron = 0;
            for (var f : r) entraron += f.get() ? 1 : 0;
            assertThat(entraron).isEqualTo(5);
        }
        verify(almacen, times(5)).guardar(any(), any(), any());
    }

    @Test
    @DisplayName("concurrencia: la duena frena mientras se pide el codigo, y ninguna de las dos cae por el cruce")
    void frenarMientrasPideElCodigo() throws Exception {
        for (int vuelta = 0; vuelta < 8; vuelta++) {
            Persona duenia = persona();
            Pedido p = aprobado(duenia);
            avanzar(ESPERA);
            var largada = new CyclicBarrier(2);
            try (var hilos = Executors.newFixedThreadPool(2)) {
                var freno1 = hilos.submit(() -> {
                    largada.await();
                    return frenar(duenia);
                });
                var codigo = hilos.submit(() -> {
                    largada.await();
                    try {
                        return ayuda.pedirCodigoFinal(p.id(), p.credencial(), origen());
                    } catch (ErrorDeNegocio frenada) {
                        return null;
                    }
                });
                assertThat(freno1.get()).isEqualTo(1);
                var emitido = codigo.get();
                if (emitido != null) {
                    assertThat(confirmar(emitido.pedidoId(), correo.ultimo().codigo(), CLAVE_NUEVA)
                                    .exito())
                            .as("aunque haya salido, ya no sirve")
                            .isFalse();
                }
            }
        }
    }

    @Test
    @DisplayName(
            "rechaza · las fotos de un pedido terminado se conservan noventa dias y despues se dan de baja, una vez")
    void conservacionDeFotos() {
        Pedido p = enRevision(persona());
        servicio.execute(t -> equipo.rechazar(p.id(), "No es la misma persona", operador(ana)));
        avanzar(Duration.ofDays(89));
        vencer();
        assertThat(deBaja(p.id())).isFalse();
        avanzar(Duration.ofDays(2));
        vencer();
        assertThat(deBaja(p.id())).isTrue();
        org.mockito.Mockito.clearInvocations(almacen);
        vencer();
        verify(almacen, org.mockito.Mockito.never()).marcarDeBaja(any(), any());
    }

    @Test
    @DisplayName("cuadre: quien declaro que perdio el autenticador recupera sin el; quien no lo dijo, lo conserva")
    void autenticadorPerdido() {
        for (boolean perdido : new boolean[] {true, false}) {
            Persona duenia = persona();
            fixtura.factor(duenia.id(), "TOTP", true, true);
            perdioAutenticador = perdido;
            Pedido p = enRevision(duenia);
            assertThat(verificar(p.id(), ana).getPerdioAutenticador())
                    .as("quien firma lo ve")
                    .isEqualTo(perdido);
            aprobar(p.id(), beto);
            avanzar(ESPERA);
            var codigo = ayuda.pedirCodigoFinal(p.id(), p.credencial(), origen());
            assertThat(confirmar(codigo.pedidoId(), correo.ultimo().codigo(), CLAVE_NUEVA)
                            .exito())
                    .isTrue();
            assertThat(cuantos(
                            "SELECT count(*) FROM identidad.factor_mfa WHERE usuario_id = ? AND activo", duenia.id()))
                    .isEqualTo(perdido ? 0 : 1);
            assertThat(correo.reemplazados).contains(duenia.correo());
        }
    }

    @Test
    @DisplayName("rechaza · quien firma ve que la duena ya freno uno y que hay otro pedido vivo")
    void loQueVeQuienFirma() {
        Persona duenia = persona();
        aprobado(duenia);
        frenar(duenia);
        Pedido segundo = enRevision(duenia);
        enRevision(duenia);
        var visto = verificar(segundo.id(), ana);
        assertThat(visto.getVecesFrenada()).isEqualTo(1);
        assertThat(visto.getOtrosPedidosVivos()).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza · muchos pedidos desde una misma direccion dejan de mandar correos, con la misma respuesta")
    void topePorOrigen() {
        String ip = "2001:db8::"
                + Integer.toHexString(
                        java.util.concurrent.ThreadLocalRandom.current().nextInt(1, 65535));
        var desde = new bo.aportaya.identidad.aplicacion.InvitacionesDeCuenta.Origen(
                ip, "prueba", new Traza(UUID.randomUUID().toString()));
        siembra.execute(
                """
                INSERT INTO identidad.recuperacion_asistida (id, estado, correo_nuevo, hash_codigo, codigo_expira_en,
                codigo_intentos, fotos_subidas, perdio_autenticador, solicitada_en, ip_origen,
                huella_identificador, retenida_segundos)
                SELECT gen_random_uuid(), 'CORREO_POR_CONFIRMAR', 'x' || n || '@ejemplo.test', 'h', now(), 0, 0, false,
                       ?::timestamptz, ?::inet, 'h' || n, 0 FROM generate_series(1, 1000) n
                """,
                ahora(),
                ip);
        int antes = correo.enviados.size();
        var r = ayuda.solicitar(
                new CU09RecuperarConAyuda.Solicitud(
                        UUID.randomUUID(),
                        TelefonosDePrueba.unico(),
                        "otro-" + UUID.randomUUID() + "@ejemplo.test",
                        false,
                        null),
                desde);
        assertThat(r.vigenciaSegundos()).isEqualTo(900);
        assertThat(correo.enviados).hasSize(antes);
    }

    @Test
    @DisplayName("reintento · con el almacen caido no se anota nada, y cuando vuelve se dan de baja las tres")
    void almacenCaidoYRecuperado() {
        Pedido p = enRevision(persona());
        servicio.execute(t -> equipo.rechazar(p.id(), "No es la misma persona", operador(ana)));
        avanzar(Duration.ofDays(91));
        org.mockito.Mockito.doThrow(new IllegalStateException("almacen caido"))
                .when(almacen)
                .marcarDeBaja(any(), any());
        vencer();
        assertThat(deBaja(p.id())).isFalse();
        org.mockito.Mockito.doNothing().when(almacen).marcarDeBaja(any(), any());
        org.mockito.Mockito.clearInvocations(almacen);
        vencer();
        assertThat(deBaja(p.id())).isTrue();
        verify(almacen, org.mockito.Mockito.atLeast(3)).marcarDeBaja(any(), any());
    }

    @Test
    @DisplayName(
            "concurrencia: de varias subidas a la vez de la misma cara queda una, y todas las demas se dan de baja")
    void ningunaFotoHuerfana() throws Exception {
        Pedido p = correoConfirmado(TelefonosDePrueba.unico());
        var largada = new CyclicBarrier(5);
        try (var hilos = Executors.newFixedThreadPool(5)) {
            for (var f : hilos.invokeAll(java.util.Collections.nCopies(5, (Callable<Object>) () -> {
                largada.await();
                return ayuda.subirFoto(p.id(), p.credencial(), "SELFIE", foto(), origen());
            }))) {
                f.get();
            }
        }
        var dadasDeBaja = org.mockito.ArgumentCaptor.forClass(bo.aportaya.plataforma.archivos.ClaveObjeto.class);
        verify(almacen, times(4)).marcarDeBaja(dadasDeBaja.capture(), any());
        String queda = (String)
                siembra.fetchValue("SELECT clave_selfie FROM identidad.recuperacion_asistida WHERE id = ?", p.id());
        assertThat(dadasDeBaja.getAllValues().stream().map(Object::toString))
                .doesNotHaveDuplicates()
                .doesNotContain(queda);
    }

    @Test
    @DisplayName("compensa · si el pedido se mando a revision mientras subia, esa foto no queda suelta")
    void fotoQueLlegaTarde() {
        Pedido p = correoConfirmado(TelefonosDePrueba.unico());
        CARAS.forEach(c -> ayuda.subirFoto(p.id(), p.credencial(), c, foto(), origen()));
        org.mockito.Mockito.clearInvocations(almacen);
        when(almacen.guardar(any(), any(), any())).thenAnswer(i -> {
            ayuda.enviar(p.id(), p.credencial(), origen());
            return new bo.aportaya.plataforma.archivos.ArchivoGuardado(
                    bo.aportaya.plataforma.archivos.ClaveObjeto.de("s3://identidad/" + p.id() + "/tarde"),
                    "0".repeat(64),
                    "image/jpeg",
                    10);
        });
        rechaza("AP-CU09-15", () -> ayuda.subirFoto(p.id(), p.credencial(), "SELFIE", foto(), origen()));
        verify(almacen)
                .marcarDeBaja(
                        org.mockito.ArgumentMatchers.argThat(c -> c.toString().endsWith("/tarde")), any());
    }

    @Test
    @DisplayName(
            "rechaza · con otro pedido ya verificado dice cual es; al rechazar ese, aunque este aprobado, el de la duena sigue")
    void otroPedidoEnCurso() {
        Persona duenia = persona();
        Pedido delImpostor = aprobado(duenia);
        Pedido suyo = enRevision(duenia);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> verificar(suyo.id(), ana))
                .isInstanceOfSatisfying(ErrorDeNegocio.class, e -> {
                    assertThat(e.codigo().valor()).isEqualTo("AP-CU09-19");
                    assertThat(e.detalle())
                            .containsEntry("pedidoEnCurso", delImpostor.id().toString());
                });
        avanzar(ESPERA);
        var codigo = ayuda.pedirCodigoFinal(delImpostor.id(), delImpostor.credencial(), origen());
        String recibido = correo.ultimo().codigo();
        servicio.execute(t -> equipo.rechazar(delImpostor.id(), "Las fotos son de otra persona", operador(beto)));
        assertThat(confirmar(codigo.pedidoId(), recibido, CLAVE_NUEVA).exito())
                .as("el codigo que ya habia salido murio con el rechazo")
                .isFalse();
        assertThat(verificar(suyo.id(), ana).getEstado().getValue()).isEqualTo("VERIFICADA");
    }

    @Test
    @DisplayName(
            "rechaza · dos verificaciones a la vez de dos pedidos de la misma persona: entra una y la otra dice por que")
    void dosPedidosALaVez() throws Exception {
        Persona duenia = persona();
        var pedidos = java.util.List.of(enRevision(duenia), enRevision(duenia));
        var largada = new CyclicBarrier(2);
        try (var hilos = Executors.newFixedThreadPool(2)) {
            var r = hilos.invokeAll(pedidos.stream()
                    .map(p -> (Callable<String>) () -> {
                        largada.await();
                        try {
                            verificar(p.id(), ana);
                            return "OK";
                        } catch (ErrorDeNegocio e) {
                            return e.codigo().valor();
                        }
                    })
                    .toList());
            assertThat(java.util.List.of(r.get(0).get(), r.get(1).get())).containsExactlyInAnyOrder("OK", "AP-CU09-19");
        }
    }

    private void vencer() {
        vencimiento.ejecutar(new Traza(UUID.randomUUID().toString()));
    }

    private static boolean deBaja(UUID id) {
        return siembra.fetchValue("SELECT fotos_de_baja_en FROM identidad.recuperacion_asistida WHERE id = ?", id)
                != null;
    }
}
