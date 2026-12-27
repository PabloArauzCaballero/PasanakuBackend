package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H2.S7.M2–M3 · CU-150 contra PostgreSQL real: agregados solo de reseñas PUBLICADAS, sentimiento por reglas con los
 * terminos de la base, rango ≤ 366 dias, reseñas y sugerencias del portal y la respuesta por el adaptador TRANSITORIO
 * declarado de CU-141 (brecha L1-B6). Compras, reseñas y sugerencias SINTETICAS de la fixture.
 */
class CU150AnaliticaDelSocioTest extends BaseDeSocios {

    /** Una compra ENTREGA_CONFIRMADA de un comprador sintetico; devuelve {compra, comprador}. */
    static UUID[] compraEntregada(UUID socio, UUID publicacion) {
        return compraEntregada(socio, publicacion, null);
    }

    static UUID[] compraEntregada(UUID socio, UUID publicacion, UUID sucursal) {
        UUID comprador = usuario();
        UUID compra = UUID.randomUUID();
        fixtura.execute(
                """
                INSERT INTO publicidad.compra_a_aliado
                    (id, publicacion_comercial_id, socio_comercial_id, comprada_por, cuenta_billetera_id, retencion_id,
                     monto, moneda, estado, clave_idempotencia, actualizada_en, sucursal_socio_id)
                VALUES (?, ?, ?, ?, ?, ?, 40.00, 'BOB', 'ENTREGA_CONFIRMADA', ?, now(), ?)
                """,
                compra,
                publicacion,
                socio,
                comprador,
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID().toString(),
                sucursal);
        return new UUID[] {compra, comprador};
    }

    static UUID resena(UUID socio, UUID publicacion, int estrellas, String texto, String estado) {
        return resena(socio, publicacion, estrellas, texto, estado, null);
    }

    static UUID resena(UUID socio, UUID publicacion, int estrellas, String texto, String estado, UUID sucursal) {
        UUID[] c = compraEntregada(socio, publicacion, sucursal);
        UUID id = UUID.randomUUID();
        fixtura.execute(
                """
                INSERT INTO publicidad.resena_compra
                    (id, compra_a_aliado_id, publicacion_comercial_id, socio_comercial_id, escrita_por, estrellas_producto,
                     estrellas_socio, texto, estado_moderacion, clave_idempotencia, actualizada_en)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, now())
                """,
                id,
                c[0],
                publicacion,
                socio,
                c[1],
                estrellas,
                estrellas,
                texto,
                estado,
                UUID.randomUUID().toString());
        return id;
    }

    static UUID sugerencia(UUID socio, UUID publicacion) {
        return sugerencia(socio, publicacion, null);
    }

    static UUID sugerencia(UUID socio, UUID publicacion, UUID sucursal) {
        UUID[] c = compraEntregada(socio, publicacion, sucursal);
        UUID id = UUID.randomUUID();
        fixtura.execute(
                """
                INSERT INTO publicidad.sugerencia_socio
                    (id, socio_comercial_id, compra_a_aliado_id, sugerida_por, tipo, estrellas, texto, estado, clave_idempotencia)
                VALUES (?, ?, ?, ?, 'MEJORA', 4, 'Sugerencia sintetica', 'RECIBIDA', ?)
                """,
                id,
                socio,
                c[0],
                c[1],
                UUID.randomUUID().toString());
        return id;
    }

    @Test
    @DisplayName("Dadas dos reseñas PUBLICADAS del socio con 5 y 3 estrellas y una EN_REVISION con 1 · "
            + "Cuando el ADMIN ve la analítica · Entonces el promedio es 4.0 con 2 reseñas")
    void promedio() {
        UUID socio = socioActivoConProducto();
        UUID admin = vinculado(socio, "ADMIN");
        UUID pub = productoSintetico(socio, "PUBLICADA", "APROBADA");
        resena(socio, pub, 5, "excelente", "PUBLICADA");
        resena(socio, pub, 3, null, "PUBLICADA");
        resena(socio, pub, 1, "tarde", "EN_REVISION");
        var a = cu150.ver(socio, null, null, portal(admin));
        assertThat(a.socio().promedio()).contains("4.0");
        assertThat(a.socio().cantidad()).isEqualTo(2);
        assertThat(a.ventasConfirmadas()).isEqualTo(3);
        assertThat(a.tendencia()).isNotEmpty();
        assertThat(a.terminos()).extracting(t -> t.termino()).containsExactly("excelente");
    }

    @Test
    @DisplayName("Dada una reseña con el texto \"no me gustó, llegó tarde\" · Cuando se calcula el sentimiento · "
            + "Entonces cuenta como negativa")
    void sentimientoNegativo() {
        UUID socio = socioActivoConProducto();
        UUID atencion = vinculado(socio, "ATENCION");
        resena(socio, productoSintetico(socio, "PUBLICADA", "APROBADA"), 4, "no me gustó, llegó tarde", "PUBLICADA");
        var a = cu150.ver(socio, null, null, portal(atencion));
        assertThat(a.negativas()).isEqualTo(1);
        assertThat(a.positivas()).isZero();
    }

    @Test
    @DisplayName("Dado un rango de 400 días · Cuando el ADMIN pide la analítica · Entonces recibe 400 AP-CU150-01")
    void rango() {
        UUID socio = socioNuevo();
        UUID admin = vinculado(socio, "ADMIN");
        LocalDate hasta = LocalDate.of(2026, 12, 5);
        assertThatThrownBy(() -> cu150.ver(socio, hasta.minusDays(399), hasta, portal(admin)))
                .isInstanceOfSatisfying(ErrorDeSocio.class, x -> {
                    assertThat(x.estado()).isEqualTo(400);
                    assertThat(x.codigo()).isEqualTo("AP-CU150-01");
                });
        assertThat(cu150.ver(socio, hasta.minusDays(365), hasta, portal(admin))
                        .socio()
                        .cantidad())
                .isZero();
    }

    @Test
    @DisplayName(
            "rechaza una reseña sin compra entregada (R-PUB-10) y responder siendo VENTAS (403 AP-CU150-02) o dos veces (409)")
    void responder() {
        UUID socio = socioActivoConProducto();
        UUID pub = productoSintetico(socio, "PUBLICADA", "APROBADA");
        UUID r = resena(socio, pub, 2, "tarde", "PUBLICADA");
        UUID ventas = vinculado(socio, "VENTAS");
        UUID atencion = vinculado(socio, "ATENCION");
        assertThatThrownBy(() -> cu150.responder(
                        socio, r, "Gracias, lo revisamos", UUID.randomUUID().toString(), portal(ventas)))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, x -> assertThat(x.codigo()).isEqualTo("AP-CU150-02"));
        assertThatThrownBy(() -> cu150.responder(
                        socio,
                        r,
                        "Escribinos a ventas@ejemplo.bo",
                        UUID.randomUUID().toString(),
                        portal(atencion)))
                .isInstanceOf(ErrorDeNegocio.class);
        String clave = UUID.randomUUID().toString();
        var respondida = cu150.responder(socio, r, "Gracias, lo revisamos", clave, portal(atencion));
        assertThat(respondida.respuesta()).isEqualTo("Gracias, lo revisamos");
        assertThat(cu150.responder(socio, r, "Gracias, lo revisamos", clave, portal(atencion))
                        .id())
                .isEqualTo(r);
        assertThatThrownBy(() -> cu150.responder(
                        socio, r, "Otra respuesta", UUID.randomUUID().toString(), portal(atencion)))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, x -> assertThat(x.codigo()).isEqualTo("AP-CU141-04"));
        assertThat(cu150.resenas(socio, true, 10, null, portal(atencion)).items())
                .isEmpty();
        UUID otroComprador = usuario();
        assertThatThrownBy(() -> fixtura.execute(
                        """
                        INSERT INTO publicidad.resena_compra
                            (compra_a_aliado_id, publicacion_comercial_id, socio_comercial_id, escrita_por, estrellas_producto,
                             estrellas_socio, estado_moderacion, clave_idempotencia, actualizada_en)
                        SELECT compra_a_aliado_id, publicacion_comercial_id, socio_comercial_id, ?, 5, 5, 'PUBLICADA', ?, now()
                          FROM publicidad.resena_compra WHERE id = ?
                        """,
                        otroComprador,
                        UUID.randomUUID().toString(),
                        r))
                .hasMessageContaining("R-PUB-10");
    }

    @Test
    @DisplayName(
            "rechaza leer una sugerencia de otro socio (404); marcar leída es idempotente y la habilita una compra (R-PUB-11)")
    void sugerencias() {
        UUID socio = socioActivoConProducto();
        UUID admin = vinculado(socio, "ADMIN");
        UUID s = sugerencia(socio, productoSintetico(socio, "PUBLICADA", "APROBADA"));
        assertThat(cu150.sugerencias(socio, "RECIBIDA", 10, null, portal(admin)).items())
                .hasSize(1);
        cu150.marcarLeida(socio, s, portal(admin));
        cu150.marcarLeida(socio, s, portal(admin));
        assertThat(cu150.sugerencias(socio, "LEIDA", 10, null, portal(admin)).items())
                .hasSize(1);
        assertThat(cu150.ver(socio, null, null, portal(admin)).sugerenciasSinLeer())
                .isZero();
        UUID otro = socioActivoConProducto();
        assertThatThrownBy(() -> cu150.marcarLeida(otro, s, portal(vinculado(otro, "ADMIN"))))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, x -> assertThat(x.estado()).isEqualTo(404));
        assertThatThrownBy(() -> fixtura.execute(
                        """
                        INSERT INTO publicidad.sugerencia_socio
                            (socio_comercial_id, compra_a_aliado_id, sugerida_por, tipo, estrellas, texto, estado, clave_idempotencia)
                        SELECT ?, compra_a_aliado_id, sugerida_por, 'OTRO', 3, 'x', 'RECIBIDA', ?
                          FROM publicidad.sugerencia_socio WHERE id = ?
                        """,
                        otro,
                        UUID.randomUUID().toString(),
                        s))
                .hasMessageContaining("R-PUB-11");
    }

    @Test
    @DisplayName(
            "rechaza listar las reseñas de un socio ajeno (404) a quien representa a otro, a quien no representa a nadie y a quien fue revocado")
    void resenasDeUnSocioAjenoSeNiegan() {
        UUID socio = socioActivoConProducto();
        resena(socio, productoSintetico(socio, "PUBLICADA", "APROBADA"), 5, "excelente", "PUBLICADA");
        UUID propio = vinculado(socio, "ADMIN");
        assertThat(cu150.resenas(socio, false, 10, null, portal(propio)).items())
                .hasSize(1);

        UUID otro = socioActivoConProducto();
        UUID deOtroSocio = vinculado(otro, "ADMIN");
        UUID sinSocio = usuario();
        UUID revocado = usuario();
        fixtura.execute(
                """
                INSERT INTO publicidad.representante_socio_comercial (socio_comercial_id, usuario_id, estado, rol, registrado_por)
                VALUES (?, ?, 'REVOCADO', 'ADMIN', ?)
                """,
                socio,
                revocado,
                revocado);
        for (UUID ajeno : java.util.List.of(deOtroSocio, sinSocio, revocado)) {
            assertThatThrownBy(() -> cu150.resenas(socio, false, 10, null, portal(ajeno)))
                    .isInstanceOfSatisfying(
                            ErrorDeSocio.class, x -> assertThat(x.estado()).isEqualTo(404));
        }
    }
}
