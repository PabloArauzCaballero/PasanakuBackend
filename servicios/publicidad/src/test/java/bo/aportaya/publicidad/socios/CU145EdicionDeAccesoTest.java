package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.publicidad.socios.aplicacion.AsignacionDeAcceso;
import bo.aportaya.publicidad.socios.dominio.AccesosDeIdentidad.EstadoDeAcceso;
import bo.aportaya.publicidad.socios.dominio.AccesosDeIdentidad.Invitado;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.PermisoDelSocio;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-145 · editar un acceso: dos a la vez, el rastro que deja, el ultimo administrador y el reenvio. PostgreSQL real. */
class CU145EdicionDeAccesoTest extends BaseDePermisos {

    @Test
    @DisplayName(
            "Dadas dos personas que editan al mismo usuario sobre la misma versión · Cuando las dos guardan a la vez · Entonces una queda guardada entera y la otra recibe 409 AP-CU145-12")
    void edicionSimultanea() throws Exception {
        UUID socio = socioActivoConProducto();
        UUID a = vinculado(socio, "ADMIN");
        UUID b = vinculado(socio, "ADMIN");
        UUID rep = vinculo(socio, aMedidaEn(socio, a, PermisoDelSocio.PRODUCTOS_VER));
        var largada = new CountDownLatch(1);
        var hilos = Executors.newFixedThreadPool(2);
        java.util.function.BiFunction<UUID, PermisoDelSocio, java.util.concurrent.Future<String>> edita =
                (quien, permiso) -> hilos.submit(() -> {
                    largada.await();
                    try {
                        cambios.editar(socio, rep, aMedida(permiso), 1, portal(quien), false);
                        return permiso.name();
                    } catch (ErrorDeSocio e) {
                        return e.codigo();
                    }
                });
        var una = edita.apply(a, PermisoDelSocio.RESENAS_VER);
        var otra = edita.apply(b, PermisoDelSocio.ANALITICA_VER);
        largada.countDown();
        List<String> salidas = List.of(una.get(), otra.get());
        hilos.shutdown();
        assertThat(salidas).contains("AP-CU145-12");
        String gano =
                salidas.stream().filter(x -> !x.startsWith("AP-")).findFirst().orElseThrow();
        assertThat(uno(
                        """
                        SELECT string_agg(permiso, ',') FROM publicidad.permiso_usuario_socio
                         WHERE representante_socio_comercial_id = ? AND revocado_en IS NULL
                        """,
                        rep))
                .as("queda entero lo de quien ganó, no una mezcla")
                .isEqualTo(gano);
        assertThat(uno("SELECT version FROM publicidad.representante_socio_comercial WHERE id = ?", rep))
                .isEqualTo("2");
        System.out.println("CONCURRENCIA | dos ediciones sobre la version 1 -> " + salidas);
    }

    @Test
    @DisplayName(
            "cuadre: quitar un permiso lo marca con autor y no lo borra, y cada cambio queda a nombre de quien lo hizo (R-PUB-33)")
    void rastro() {
        UUID socio = socioActivoConProducto();
        UUID admin = vinculado(socio, "ADMIN");
        UUID rep =
                vinculo(socio, aMedidaEn(socio, admin, PermisoDelSocio.PRODUCTOS_EDITAR, PermisoDelSocio.RESENAS_VER));
        var v = cambios.editar(socio, rep, aMedida(PermisoDelSocio.RESENAS_VER), 1, portal(admin), false);
        assertThat(v.vinculo().version()).isEqualTo(2);
        assertThat(contar(
                        """
                        SELECT count(*) FROM publicidad.permiso_usuario_socio
                         WHERE representante_socio_comercial_id = ? AND revocado_por = ? AND revocado_en IS NOT NULL
                        """,
                        rep,
                        admin))
                .as("PRODUCTOS_EDITAR y el PRODUCTOS_VER que traía")
                .isEqualTo(2);
        assertThat(contar(
                        "SELECT count(*) FROM comun.bitacora_evento WHERE entidad_id = ? AND actor_usuario_id = ?",
                        rep,
                        admin))
                .isEqualTo(2);
        // Guardar lo mismo no cambia la version ni deja otra fila.
        assertThat(cambios.editar(socio, rep, aMedida(PermisoDelSocio.RESENAS_VER), 2, portal(admin), false)
                        .vinculo()
                        .version())
                .isEqualTo(2);
    }

    @Test
    @DisplayName("rechaza dejar al negocio con un único administrador que todavía no abrió su invitación")
    void administradorSinAcceso() {
        UUID socio = socioActivoConProducto();
        UUID admin = vinculado(socio, "ADMIN");
        UUID pendiente = invitar(socio, admin, rol("ADMIN"));
        accesos.estados.put(pendiente, EstadoDeAcceso.INVITACION_PENDIENTE);
        rechaza(
                409,
                "AP-CU145-04",
                () -> cambios.revocar(
                        socio, vinculo(socio, admin), UUID.randomUUID().toString(), portal(admin), false));
        accesos.estados.put(pendiente, EstadoDeAcceso.ACTIVO);
        assertThat(cambios.revocar(
                                socio, vinculo(socio, admin), UUID.randomUUID().toString(), portal(admin), false)
                        .vinculo()
                        .estado())
                .isEqualTo("REVOCADO");

        UUID recien = socioActivoConProducto();
        var malEscrito = cu145.invitar(
                recien,
                new Invitado("mal" + SECUENCIA.incrementAndGet() + "@ejemplo.bo", "Persona Prueba", null, null),
                rol("ADMIN"),
                UUID.randomUUID().toString(),
                sesionDe(usuario()),
                true);
        assertThat(cambios.revocar(
                                recien,
                                malEscrito.vinculo().id(),
                                UUID.randomUUID().toString(),
                                sesionDe(usuario()),
                                true)
                        .vinculo()
                        .estado())
                .isEqualTo("REVOCADO");
    }

    @Test
    @DisplayName(
            "reintento del reenvío: manda uno nuevo a quien está pendiente y ninguno repetido; a quien ya entró, 409")
    void reenviar() {
        UUID socio = socioActivoConProducto();
        UUID admin = vinculado(socio, "ADMIN");
        UUID ana = invitar(socio, admin, rol("VENTAS"));
        UUID rep = vinculo(socio, ana);
        rechaza(
                409,
                "AP-CU145-01",
                () -> cu145.reenviar(socio, rep, UUID.randomUUID().toString(), portal(admin), false));
        accesos.estados.put(ana, EstadoDeAcceso.INVITACION_VENCIDA);
        int antes = accesos.correosEnviados.size();
        String clave = UUID.randomUUID().toString();
        cu145.reenviar(socio, rep, clave, portal(admin), false);
        cu145.reenviar(socio, rep, clave, portal(admin), false);
        assertThat(accesos.correosEnviados).as("la misma clave no manda dos").hasSize(antes + 1);
        accesos.caida = true;
        rechaza(
                503,
                "AP-CU145-05",
                () -> cu145.reenviar(socio, rep, UUID.randomUUID().toString(), portal(admin), false));
    }

    @Test
    @DisplayName(
            "rechaza · D9 fila 25: el operador que lista los usuarios del socio deja 1 fila de rastro por persona; el administrador del socio no; sin origen el operador no lee")
    void listarDejaRastroSoloDelOperador() {
        UUID socio = socioActivoConProducto();
        UUID admin = vinculado(socio, "ADMIN");
        UUID atencion = vinculado(socio, "ATENCION");
        UUID operador = usuario();

        // correcto: el operador lista (operador = true) y deja una fila por persona vinculada
        int n = cu145.listar(socio, sesionDe(operador), true, "10.0.0.8").size();
        assertThat(n).isGreaterThanOrEqualTo(2);
        assertThat(contar("SELECT count(*) FROM comun.registro_acceso_datos WHERE usuario_consultor_id = ?", operador))
                .isEqualTo(n);
        assertThat(contar(
                        "SELECT count(*) FROM comun.registro_acceso_datos WHERE usuario_consultor_id = ? AND usuario_afectado_id IN (?, ?)",
                        operador,
                        admin,
                        atencion))
                .isEqualTo(2);

        // limite: el administrador del socio lista lo suyo y no escribe rastro de lectura ajena
        cu145.listar(socio, portal(admin), false, "10.0.0.8");
        assertThat(contar("SELECT count(*) FROM comun.registro_acceso_datos WHERE usuario_consultor_id = ?", admin))
                .isZero();

        // invalido: el operador sin origen de la peticion no lee
        UUID sinOrigen = usuario();
        assertThatThrownBy(() -> cu145.listar(socio, sesionDe(sinOrigen), true, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(contar("SELECT count(*) FROM comun.registro_acceso_datos WHERE usuario_consultor_id = ?", sinOrigen))
                .isZero();
    }

    @Test
    @DisplayName(
            "concurrencia: dos personas invitan a la vez a la misma, nueva o revocada: queda el acceso de una sola y la otra recibe 409")
    void invitarALaVez() throws Exception {
        for (int vuelta = 0; vuelta < 6; vuelta++) {
            UUID socio = socioActivoConProducto();
            UUID a = vinculado(socio, "ADMIN");
            UUID b = vinculado(socio, "ADMIN");
            UUID persona = usuario();
            accesos.porCorreo.put("repetida@ejemplo.bo", persona);
            var juntas = new java.util.concurrent.CyclicBarrier(2);
            accesos.antesDeContestar = () -> {
                try {
                    juntas.await(5, java.util.concurrent.TimeUnit.SECONDS);
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            };
            if (vuelta % 2 == 0) {
                fixtura.execute(
                        "INSERT INTO publicidad.representante_socio_comercial (socio_comercial_id, usuario_id, estado, rol, registrado_por) VALUES (?, ?, 'REVOCADO', 'VENTAS', ?)",
                        socio,
                        persona,
                        a);
            }
            var largada = new CountDownLatch(1);
            var hilos = Executors.newFixedThreadPool(2);
            var una = hilos.submit(() -> intentar(largada, socio, a, aMedida(PermisoDelSocio.PRODUCTOS_VER)));
            var otra = hilos.submit(() -> intentar(largada, socio, b, rol("ADMIN")));
            largada.countDown();
            String deA = una.get();
            String deB = otra.get();
            hilos.shutdown();
            assertThat(List.of(deA, deB)).containsExactlyInAnyOrder("OK", "AP-CU145-01");
            assertThat(uno(
                            "SELECT rol FROM publicidad.representante_socio_comercial WHERE socio_comercial_id = ? AND usuario_id = ?",
                            socio,
                            persona))
                    .isEqualTo("OK".equals(deA) ? "A_MEDIDA" : "ADMIN");
        }
    }

    private String intentar(CountDownLatch largada, UUID socio, UUID quien, AsignacionDeAcceso acceso)
            throws Exception {
        largada.await();
        try {
            cu145.invitar(
                    socio,
                    new Invitado("repetida@ejemplo.bo", "Persona Prueba", null, null),
                    acceso,
                    UUID.randomUUID().toString(),
                    portal(quien),
                    false);
            return "OK";
        } catch (ErrorDeSocio e) {
            return e.codigo();
        }
    }
}
