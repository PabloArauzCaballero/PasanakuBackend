package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.dominio.HorarioDeAtencion;
import bo.aportaya.publicidad.dominio.HorarioDeAtencion.Tramo;
import bo.aportaya.publicidad.dominio.Sucursal;
import bo.aportaya.publicidad.infraestructura.PerfilDeSocioRepositorio;
import bo.aportaya.publicidad.infraestructura.SucursalesRepositorio;
import bo.aportaya.publicidad.socios.aplicacion.CU161Sucursales;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-161 contra PostgreSQL real con el rol del servicio. Direcciones y coordenadas SINTETICAS. */
class CU161SucursalesTest extends BaseDeSocios {

    private static final HorarioDeAtencion PARTIDO =
            new HorarioDeAtencion(List.of(new Tramo(1, "14:30", "18:30"), new Tramo(1, "08:30", "12:30")));

    private static final int POR_NEGOCIO = 5;
    private CU161Sucursales cu161;
    private UUID socio;
    private UUID admin;

    @BeforeEach
    void armar() {
        cu161 = new CU161Sucursales(
                tx,
                roles,
                new SucursalesRepositorio(),
                new PerfilDeSocioRepositorio(),
                Reloj.delSistema(),
                POR_NEGOCIO);
        socio = socioActivoConProducto();
        admin = vinculado(socio, "ADMIN");
    }

    static Sucursal.Datos datos(String nombre, HorarioDeAtencion horario) {
        return new Sucursal.Datos(
                nombre,
                "Calle de prueba 123",
                "La Paz",
                null,
                new BigDecimal("-16.495545"),
                new BigDecimal("-68.133623"),
                horario);
    }

    private static String clave() {
        return UUID.randomUUID().toString();
    }

    private static void esperar(
            int estado, String codigo, org.assertj.core.api.ThrowableAssert.ThrowingCallable accion) {
        assertThatThrownBy(accion).isInstanceOfSatisfying(ErrorDeSocio.class, e -> {
            assertThat(e.estado()).isEqualTo(estado);
            assertThat(e.codigo()).isEqualTo(codigo);
        });
    }

    @Test
    @DisplayName(
            "Dado un ADMIN del negocio · Cuando crea una sucursal dos veces con la misma clave · Entonces queda una sola sucursal ACTIVA y se ve en la tienda")
    void crearDosVeces() {
        String clave = clave();
        Sucursal una = cu161.crear(socio, datos("Centro", PARTIDO), clave, portal(admin));
        Sucursal otra = cu161.crear(socio, datos("Centro", PARTIDO), clave, portal(admin));
        assertThat(otra).isEqualTo(una);
        assertThat(una.activa()).isTrue();
        assertThat(una.horario().tramos()).extracting(Tramo::abre).containsExactly("08:30", "14:30");
        assertThat(cu161.publicas(socio, sesionDe(usuario())).orElseThrow()).containsExactly(una);
        assertThat(contar("SELECT count(*) FROM publicidad.sucursal_socio WHERE socio_comercial_id = ?", socio))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un horario con dos tramos del lunes que se pisan · Cuando el ADMIN guarda la sucursal · Entonces recibe 422 AP-CU161-02 y no se guarda nada")
    void horarioPisado() {
        var pisado = new HorarioDeAtencion(List.of(new Tramo(1, "08:00", "13:00"), new Tramo(1, "12:00", "18:00")));
        assertThatThrownBy(() -> cu161.crear(socio, datos("Centro", pisado), clave(), portal(admin)))
                .isInstanceOfSatisfying(ErrorDeNegocio.class, e -> {
                    assertThat(e.codigo().valor()).isEqualTo("AP-CU161-02");
                    assertThat(e.detalle()).containsEntry("campo", "horario").containsEntry("abre", "12:00");
                });
        assertThat(cu161.delPortal(socio, portal(admin))).isEmpty();
    }

    @Test
    @DisplayName(
            "Dado un usuario VENTAS o un ADMIN de otro negocio · Cuando intenta editar la sucursal · Entonces recibe 403 o 404 y nada cambia")
    void soloAdminDeEseNegocio() {
        Sucursal s = cu161.crear(socio, datos("Centro", PARTIDO), clave(), portal(admin));
        UUID ventas = vinculado(socio, "VENTAS");
        UUID atencion = vinculado(socio, "ATENCION");
        UUID otroSocio = socioActivoConProducto();
        UUID ajeno = vinculado(otroSocio, "ADMIN");
        esperar(403, "AP-CU161-01", () -> cu161.editar(socio, s.id(), datos("X1", PARTIDO), true, portal(ventas)));
        esperar(403, "AP-CU161-01", () -> cu161.crear(socio, datos("X2", PARTIDO), clave(), portal(atencion)));
        esperar(404, "AP-VAL-05", () -> cu161.editar(socio, s.id(), datos("X3", PARTIDO), true, portal(ajeno)));
        // El ADMIN de otro negocio, por SU ruta, tampoco alcanza la sucursal de este.
        esperar(404, "AP-VAL-05", () -> cu161.editar(otroSocio, s.id(), datos("X4", PARTIDO), true, portal(ajeno)));
        esperar(404, "AP-VAL-05", () -> cu161.delPortal(socio, portal(ajeno)));
        assertThat(cu161.delPortal(socio, portal(ventas))).containsExactly(s);
        assertThat(cu161.delPortal(socio, portal(atencion))).containsExactly(s);
    }

    @Test
    @DisplayName("rechaza un nombre repetido con otra mayúscula o acento (409) y pasar el tope del negocio (422)")
    void nombreYTope() {
        cu161.crear(socio, datos("Miraflores Sur", PARTIDO), clave(), portal(admin));
        Sucursal otra = cu161.crear(socio, datos("Centro", PARTIDO), clave(), portal(admin));
        esperar(409, "AP-CU161-03", () -> cu161.crear(socio, datos("miraflóres sur", PARTIDO), clave(), portal(admin)));
        esperar(
                409,
                "AP-CU161-03",
                () -> cu161.editar(socio, otra.id(), datos("MIRAFLORES SUR", PARTIDO), true, portal(admin)));
        fixtura.execute(
                """
                INSERT INTO publicidad.sucursal_socio (socio_comercial_id, nombre, direccion, ciudad, latitud, longitud, horario, estado, clave_idempotencia, actualizada_en)
                SELECT ?, 'Local ' || n, 'Calle', 'La Paz', 0, 0, '[]', 'ACTIVA', gen_random_uuid()::text, now()
                  FROM generate_series(3, ?) n
                """,
                socio,
                POR_NEGOCIO);
        assertThatThrownBy(() -> cu161.crear(socio, datos("Una mas", PARTIDO), clave(), portal(admin)))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU161-04"));
        assertThat(cu161.delPortal(socio, portal(admin))).hasSize(POR_NEGOCIO);
    }

    @Test
    @DisplayName(
            "Dado un negocio con una sucursal inactiva · Cuando una persona mira dónde retirar · Entonces ve solo las activas, y ninguna si el negocio no está ACTIVO")
    void visibilidad() {
        Sucursal s = cu161.crear(socio, datos("Centro", PARTIDO), clave(), portal(admin));
        cu161.editar(socio, s.id(), datos("Centro", PARTIDO), false, portal(admin));
        assertThat(cu161.publicas(socio, sesionDe(usuario())).orElseThrow()).isEmpty();
        assertThat(cu161.delPortal(socio, portal(admin))).hasSize(1);
        fixtura.execute("UPDATE publicidad.socio_comercial SET estado = 'SUSPENDIDO' WHERE id = ?", socio);
        assertThat(cu161.publicas(socio, sesionDe(usuario()))).isEmpty();
        esperar(422, "AP-CU144-04", () -> cu161.crear(socio, datos("Otra", PARTIDO), clave(), portal(admin)));
    }

    @Test
    @DisplayName("rechaza la base coordenadas fuera de rango y un horario que no es una lista (R-PUB-17)")
    void laBaseLoExige() {
        for (var mala : List.of(List.of("91", "0", "[]"), List.of("0", "181", "[]"), List.of("0", "0", "{}"))) {
            assertThatThrownBy(() -> fixtura.execute(
                            """
                            INSERT INTO publicidad.sucursal_socio (socio_comercial_id, nombre, direccion, ciudad, latitud, longitud, horario, estado, clave_idempotencia, actualizada_en)
                            VALUES (?, 'Mala', 'Calle', 'La Paz', ?::numeric, ?::numeric, ?::jsonb, 'ACTIVA', gen_random_uuid()::text, now())
                            """,
                            socio,
                            mala.get(0),
                            mala.get(1),
                            mala.get(2)))
                    .hasMessageContaining("ck_sucursal_socio_");
        }
    }
}
