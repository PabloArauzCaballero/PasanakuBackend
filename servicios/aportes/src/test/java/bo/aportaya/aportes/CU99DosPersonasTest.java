package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.aportes.aplicacion.CU99EnrutarProveedor.EntradaAlta;
import bo.aportaya.aportes.aplicacion.CU99EnrutarProveedor.EntradaEnrutamiento;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** CU-99 · R-TAR-31: quien da de alta un proveedor de pago no lo activa. Todo corre como {@code svc_aportes}. */
class CU99DosPersonasTest extends BaseDeAportes {

    private final ContextoSesion quien = contextoDe(fixtura.usuario());
    private final ContextoSesion otra = contextoDe(fixtura.usuario());

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private UUID alta(String codigo) {
        var entrada = new EntradaAlta(
                codigo,
                "Pasarela " + codigo,
                "PASARELA",
                "https://" + codigo + ".test",
                "vault://pagos/" + codigo,
                new BigDecimal("0.50"),
                new BigDecimal("0.025"),
                true,
                true,
                1,
                true,
                true,
                "alta-" + UUID.randomUUID(),
                "Hace falta otra pasarela");
        return transaccion.execute(t -> proveedorCU.darDeAlta(entrada, quien)).proveedorId();
    }

    private boolean activo(UUID id) {
        return dslFixtura
                .fetchOne("SELECT activo FROM aportes.proveedor_pago WHERE id = ?", id)
                .get(0, Boolean.class);
    }

    private void rechaza(UUID id, ContextoSesion ctx, String codigo) {
        assertThatThrownBy(() -> transaccion.execute(t -> activarProveedorCU.activar(id, ctx)))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo(codigo));
    }

    @Test
    @DisplayName(
            "Dado un proveedor recién dado de alta · Cuando lo quiere activar quien lo dio de alta · Entonces AP-CU99-07, sigue apagado y no recibe ningún cobro")
    void laMismaPersonaNo() {
        UUID id = alta("solo");

        rechaza(id, quien, "AP-CU99-07");

        assertThat(activo(id)).isFalse();
        assertThatThrownBy(() ->
                        transaccion.execute(t -> proveedorCU.enrutar(EntradaEnrutamiento.primera("idem-1"), quien)))
                .hasMessageContaining("No hay proveedor disponible");
    }

    @Test
    @DisplayName(
            "Dado un proveedor recién dado de alta · Cuando lo activa otra persona · Entonces recibe cobros y queda escrito quién hizo cada cosa")
    void otraPersonaSi() {
        UUID id = alta("dosojos");

        assertThat(transaccion
                        .execute(t -> activarProveedorCU.activar(id, otra))
                        .activo())
                .isTrue();
        // Volver a activarlo, cualquiera de las dos, no cambia nada.
        assertThat(transaccion
                        .execute(t -> activarProveedorCU.activar(id, quien))
                        .activo())
                .isTrue();

        var fila = dslFixtura.fetchOne(
                "SELECT creado_por, activado_por, activado_en IS NOT NULL FROM aportes.proveedor_pago WHERE id = ?",
                id);
        assertThat(fila.get(0, UUID.class)).isEqualTo(quien.usuarioId());
        assertThat(fila.get(1, UUID.class)).isEqualTo(otra.usuarioId());
        assertThat(fila.get(2, Boolean.class)).isTrue();
        assertThat(contar(
                        "SELECT count(*)::int FROM aportes.evento_dominio WHERE tipo = 'aportes.proveedor_activado' AND agregado_id = ?",
                        id))
                .isEqualTo(1);
        assertThat(transaccion
                        .execute(t -> proveedorCU.enrutar(EntradaEnrutamiento.primera("idem-2"), quien))
                        .proveedorCodigo())
                .isEqualTo("dosojos");
    }

    @Test
    @DisplayName("concurrencia: cuatro activaciones a la vez dejan un solo aviso y una sola persona")
    void aLaVez() throws Exception {
        UUID id = alta("simultaneo");
        Callable<Boolean> intento = () ->
                transaccion.execute(t -> activarProveedorCU.activar(id, otra)).activo();
        try (var hilos = Executors.newFixedThreadPool(4)) {
            for (var f : hilos.invokeAll(List.of(intento, intento, intento, intento))) {
                assertThat(f.get()).isTrue();
            }
        }
        assertThat(contar(
                        "SELECT count(*)::int FROM aportes.evento_dominio WHERE tipo = 'aportes.proveedor_activado' AND agregado_id = ?",
                        id))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza activar uno que no existe, o uno de antes que no dice quien lo dio de alta (AP-CU99-08)")
    void noActivable() {
        rechaza(UUID.randomUUID(), otra, "AP-CU99-08");
        UUID deAntes = fixtura.proveedor("deantes", true, 1);
        dslFixtura.execute("UPDATE aportes.proveedor_pago SET activo = false WHERE id = ?", deAntes);
        rechaza(deAntes, otra, "AP-CU99-08");
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "UPDATE aportes.proveedor_pago SET activo = true WHERE id = '%1$s'",
                "UPDATE aportes.proveedor_pago SET activo = true, activado_por = creado_por WHERE id = '%1$s'",
                "UPDATE aportes.proveedor_pago SET activado_por = '%2$s' WHERE id = '%1$s'",
                "UPDATE aportes.proveedor_pago SET creado_por = '%2$s', activo = true, activado_por = creado_por WHERE id = '%1$s'",
                "UPDATE aportes.proveedor_pago SET creado_por = NULL WHERE id = '%1$s'"
            })
    @DisplayName("rechaza por R-TAR-31 tambien directo en la base, con el rol del servicio")
    void laBaseTampoco(String sql) {
        UUID id = alta("directo");

        assertThatThrownBy(
                        () -> transaccion.executeWithoutResult(t -> dsl.execute(sql.formatted(id, otra.usuarioId()))))
                .hasStackTraceContaining("R-TAR-31");

        assertThat(activo(id)).isFalse();
    }

    @Test
    @DisplayName(
            "rechaza que un servicio encienda uno sin autor: eso lo hace solo la siembra, y nunca con uno que dio de alta una persona")
    void laSiembra() {
        UUID delCatalogo = fixtura.proveedor("catalogo", true, 1);
        dslFixtura.execute("UPDATE aportes.proveedor_pago SET activo = false WHERE id = ?", delCatalogo);
        dslFixtura.execute("UPDATE aportes.proveedor_pago SET activo = true WHERE id = ?", delCatalogo);
        assertThat(activo(delCatalogo)).isTrue();

        UUID deUnaPersona = alta("persona");
        assertThatThrownBy(() -> dslFixtura.execute(
                        "UPDATE aportes.proveedor_pago SET activo = true WHERE id = ?", deUnaPersona))
                .hasStackTraceContaining("R-TAR-31");

        dslFixtura.execute("UPDATE aportes.proveedor_pago SET activo = false WHERE id = ?", delCatalogo);
        assertThatThrownBy(() -> transaccion.executeWithoutResult(
                        t -> dsl.execute("UPDATE aportes.proveedor_pago SET activo = true WHERE id = ?", delCatalogo)))
                .hasStackTraceContaining("R-TAR-31");
    }

    @Test
    @DisplayName("rechaza por R-TAR-31 insertar un proveedor ya activo, con el rol del servicio")
    void noNaceActivo() {
        assertThatThrownBy(() -> transaccion.executeWithoutResult(t -> dsl.execute(
                        """
                        INSERT INTO aportes.proveedor_pago (codigo, nombre, tipo, url_base, referencia_credenciales,
                            comision_fija, comision_porcentual, activo, prioridad, creado_por)
                        VALUES ('YA_ACTIVO', 'x', 'BANCO', 'https://x.test', 'vault://x', 0, 0, true, 1, ?)
                        """,
                        quien.usuarioId())))
                .hasStackTraceContaining("R-TAR-31");
    }

    private void rechazar(UUID id, ContextoSesion ctx) {
        transaccion.execute(t -> activarProveedorCU.rechazar(id, "No está el contrato firmado", ctx));
    }

    private List<UUID> pendientes() {
        return transaccion.execute(t -> activarProveedorCU.pendientes(null, null, 50, otra)).stream()
                .map(p -> p.id())
                .toList();
    }

    @Test
    @DisplayName(
            "Dado un proveedor recién dado de alta · Cuando otra persona lo rechaza con su motivo · Entonces deja de esperar, no recibe cobros y no se puede activar")
    void rechazado() {
        UUID id = alta("rechazado");
        assertThat(pendientes()).containsExactly(id);
        assertThatThrownBy(() -> rechazar(id, quien)).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> assertThat(
                        e.codigo().valor())
                .isEqualTo("AP-CU99-07"));

        rechazar(id, otra);
        rechazar(id, otra);

        assertThat(pendientes()).isEmpty();
        rechaza(id, contextoDe(fixtura.usuario()), "AP-CU99-08");
        assertThat(activo(id)).isFalse();
        var fila = dslFixtura.fetchOne(
                "SELECT rechazado_por, motivo_rechazo, motivo FROM aportes.proveedor_pago WHERE id = ?", id);
        assertThat(fila.get(0, UUID.class)).isEqualTo(otra.usuarioId());
        assertThat(fila.get(1, String.class)).isEqualTo("No está el contrato firmado");
        assertThat(fila.get(2, String.class)).isEqualTo("Hace falta otra pasarela");
        assertThat(contar(
                        "SELECT count(*)::int FROM aportes.evento_dominio WHERE tipo = 'aportes.proveedor_rechazado' AND agregado_id = ?",
                        id))
                .isEqualTo(1);
    }

    @Test
    void laListaVaDelMasViejoAlMasNuevoYSigueDondeQuedo() {
        UUID uno = alta("uno");
        UUID dos = alta("dos");
        UUID activo = alta("tres");
        transaccion.execute(t -> activarProveedorCU.activar(activo, otra));

        var primera = transaccion.execute(t -> activarProveedorCU.pendientes(null, null, 1, otra));
        assertThat(primera).singleElement().satisfies(p -> {
            assertThat(p.id()).isEqualTo(uno);
            assertThat(p.solicitadoPor()).isEqualTo(quien.usuarioId());
            assertThat(p.motivo()).isEqualTo("Hace falta otra pasarela");
        });
        var resto = transaccion.execute(
                t -> activarProveedorCU.pendientes(primera.get(0).solicitadoEn(), uno, 50, otra));
        assertThat(resto).extracting(p -> p.id()).containsExactly(dos);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "UPDATE aportes.proveedor_pago SET rechazado_por = creado_por, motivo_rechazo = 'x' WHERE id = '%1$s'",
                "UPDATE aportes.proveedor_pago SET rechazado_por = '%2$s' WHERE id = '%1$s'",
                "UPDATE aportes.proveedor_pago SET rechazado_por = '%2$s', motivo_rechazo = 'x', activo = true WHERE id = '%1$s'",
                "UPDATE aportes.proveedor_pago SET motivo = 'otro' WHERE id = '%1$s'"
            })
    @DisplayName("rechaza por R-TAR-31 un rechazo mal hecho directo en la base, con el rol del servicio")
    void laBaseCuidaElRechazo(String sql) {
        UUID id = alta("directo");
        assertThatThrownBy(
                        () -> transaccion.executeWithoutResult(t -> dsl.execute(sql.formatted(id, otra.usuarioId()))))
                .hasStackTraceContaining("R-TAR-31");
        assertThat(pendientes()).containsExactly(id);
    }
}
