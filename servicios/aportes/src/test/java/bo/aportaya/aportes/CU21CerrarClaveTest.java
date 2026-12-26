package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.aportes.aplicacion.HechosDeGrupos;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import bo.aportaya.plataforma.pruebas.CarreraEnLaBase;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Condicion 194 · que paso con el pago de una cuota que no contesto, por HTTP y con el rol real de la base. */
class CU21CerrarClaveTest extends BaseDePagoConSaldoPorHttp {

    @Autowired
    private HechosDeGrupos hechos;

    private final UUID clave = UUID.randomUUID();

    private Http cerrar(UUID cual) {
        try {
            var r = mvc.perform(post("/aportes/obligaciones/{id}/pago-con-saldo/claves/cierre", obligacion)
                            .with(Sesiones.de(persona, "PARTICIPANTE", "BILLETERA_OPERAR"))
                            .header("Idempotency-Key", cual.toString()))
                    .andReturn()
                    .getResponse();
            return new Http(r.getStatus(), JSON.readTree(r.getContentAsString(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static String resultado(Http r) {
        assertThat(r.estado()).as(r.json().toString()).isEqualTo(200);
        return r.json().path("resultado").asText();
    }

    private int pagos() {
        return contar("SELECT count(*)::int FROM aportes.pago WHERE obligacion_id = ?", obligacion);
    }

    @Test
    @DisplayName("reintento · hecho, dice cual y como esta, tambien rechazado; preguntar no lo cambia")
    void hecho() {
        tiene("100.00", "BOB");
        UUID pago = pagoDe(pagar(clave));

        var r = cerrar(clave);
        assertThat(resultado(r)).isEqualTo("HECHA");
        assertThat(r.json().path("pagoId").asText()).isEqualTo(pago.toString());
        assertThat(r.json().path("estadoPago").asText()).isEqualTo("EN_PROCESO");
        assertThat(r.json().at("/monto/monto").asText()).isEqualTo("100.00");

        noDebitado(pago, obligacion);
        assertThat(cerrar(clave).json().path("estadoPago").asText()).isEqualTo("RECHAZADO");
        assertThat(pagos()).isOne();
    }

    @Test
    @DisplayName(
            "reintento · sin hacer, se cierra; el que llega tarde se rechaza para siempre y con otra clave se paga")
    void tarde() {
        tiene("100.00", "BOB");
        assertThat(resultado(cerrar(clave))).isEqualTo("CERRADA");
        assertThat(resultado(cerrar(clave))).isEqualTo("CERRADA");

        var tardio = pagar(clave);
        assertThat(tardio.estado()).as(tardio.json().toString()).isEqualTo(409);
        assertThat(tardio.codigo()).isEqualTo("AP-CU00-05");
        assertThat(pagos()).isZero();
        assertThat(pagar(UUID.randomUUID()).estado()).isEqualTo(201);
    }

    @Test
    @DisplayName("concurrencia · con la cuota tomada por un pago no espera ni cierra: 409 para preguntar de nuevo")
    void enCurso() throws Exception {
        tiene("100.00", "BOB");
        try (Connection otra = BaseDePrueba.conexion()) {
            otra.setAutoCommit(false);
            try (var s = otra.prepareStatement("SELECT 1 FROM aportes.obligacion_aporte WHERE id = ? FOR UPDATE")) {
                s.setObject(1, obligacion);
                s.execute();
            }
            var r = cerrar(clave);
            assertThat(r.estado()).as(r.json().toString()).isEqualTo(409);
            assertThat(r.codigo()).isEqualTo("AP-CU00-02");
            otra.rollback();
        }
        assertThat(pagar(clave).estado()).isEqualTo(201);
    }

    @Test
    @DisplayName("concurrencia · cerrar y pagar a la vez, veinte veces: o se hizo y lo dice, o se cerro y no hay pago")
    void aLaVez() {
        for (int vuelta = 0; vuelta < 20; vuelta++) {
            persona = fixtura.usuario();
            obligacion = fixtura.obligacion(persona, "100.00", 10).id();
            tiene("100.00", "BOB");
            UUID cual = UUID.randomUUID();
            var pago = CompletableFuture.supplyAsync(() -> pagar(cual));
            var cierre = CompletableFuture.supplyAsync(() -> {
                Http r = cerrar(cual);
                while (r.estado() == 409) {
                    r = cerrar(cual);
                }
                return resultado(r);
            });
            boolean hecho = "HECHA".equals(cierre.join());
            assertThat(pago.join().estado()).as(pago.join().json().toString()).isEqualTo(hecho ? 201 : 409);
            assertThat(pagos()).isEqualTo(hecho ? 1 : 0);
        }
    }

    @Test
    @DisplayName(
            "rechaza · sin permiso, una cuota que no es suya, o que no se puede comprobar: no se dice nada ni se cierra")
    void ajena() throws Exception {
        tiene("100.00", "BOB");
        mvc.perform(post("/aportes/obligaciones/{id}/pago-con-saldo/claves/cierre", obligacion)
                        .with(Sesiones.de(persona, "PARTICIPANTE", "BILLETERA_VER"))
                        .header("Idempotency-Key", clave.toString()))
                .andExpect(status().isForbidden());
        when(hechos.admisibilidad(any(), any()))
                .thenReturn(Optional.of(new HechosDeGrupos.Admisibilidad(false, true)))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(new HechosDeGrupos.Admisibilidad(true, true)));
        assertThat(cerrar(clave).codigo()).isEqualTo("AP-CU21-06");
        assertThat(cerrar(clave).codigo()).isEqualTo("AP-CU21-07");
        assertThat(pagar(clave).estado()).isEqualTo(201);
    }

    @Test
    @DisplayName(
            "rechaza · la base sola no deja pagar con una clave cerrada, cerrar la de un pago hecho, ni borrar la marca (R-BIL-59)")
    void enLaBase() {
        tiene("100.00", "BOB");
        resultado(cerrar(clave));
        UUID hecha = UUID.randomUUID();
        UUID pago = pagoDe(pagar(hecha));

        assertThatThrownBy(() -> dslFixtura.execute(
                        "DELETE FROM aportes.clave_de_pago_cerrada WHERE clave_idempotencia = ?", clave.toString()))
                .hasMessageContaining("append");
        assertThatThrownBy(() -> dslFixtura.execute(
                        """
                        INSERT INTO aportes.clave_de_pago_cerrada (obligacion_id, clave_idempotencia, cerrada_por, cerrada_en)
                        VALUES (?, ?, ?, now())
                        """,
                        obligacion,
                        hecha.toString(),
                        persona))
                .hasMessageContaining("R-BIL-59");
        assertThatThrownBy(() -> dslFixtura.execute(
                        """
                        INSERT INTO aportes.pago
                        SELECT (jsonb_populate_record(p, jsonb_build_object('id', gen_random_uuid(), 'clave_idempotencia', ?::text,
                                'referencia_proveedor', ?::text))).*
                          FROM aportes.pago p WHERE p.id = ?
                        """,
                        clave.toString(),
                        "tardio-" + clave,
                        pago))
                .hasMessageContaining("R-BIL-59");
    }

    @Test
    @DisplayName(
            "concurrencia · por un camino que no bloquee la cuota, la base sola decide: el segundo espera y no entra (R-BIL-59)")
    void laBaseDecideSola() throws Exception {
        tiene("100.00", "BOB");
        UUID pago = pagoDe(pagar(UUID.randomUUID()));
        for (boolean primeroCierra : new boolean[] {true, false}) {
            UUID cual = UUID.randomUUID();
            String marca =
                    """
                    INSERT INTO aportes.clave_de_pago_cerrada (obligacion_id, clave_idempotencia, cerrada_por, cerrada_en)
                    VALUES ('%s', '%s', '%s', now())"""
                            .formatted(obligacion, cual, persona);
            String copia =
                    """
                    INSERT INTO aportes.pago
                    SELECT (jsonb_populate_record(p, jsonb_build_object('id', gen_random_uuid(), 'clave_idempotencia', '%s',
                            'referencia_proveedor', 'tardio-%s'))).*
                      FROM aportes.pago p WHERE p.id = '%s'"""
                            .formatted(cual, cual, pago);
            assertThat(CarreraEnLaBase.elSegundoEspera(primeroCierra ? marca : copia, primeroCierra ? copia : marca))
                    .contains("R-BIL-59");
        }
    }
}
