package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-12 / CU-24 · toda transferencia nace con su asiento (R-CTB-12, ADR-095), por HTTP y con el rol real de la base. Entre
 * personas las dos lineas caen en la misma cuenta del plan: de quien a quien lo dice el auxiliar.
 */
class CU12AsientoDeTransferenciaTest extends BaseConRolReal {

    private static final String ALIAS = "rosa.prueba";

    private UUID destino;

    @BeforeEach
    void otraPersona() {
        UUID rosa = fixtura.usuario();
        destino = fixtura.billetera(rosa, "ESTANDAR", BigDecimal.ZERO);
        otros.contesta("/grupos/participantes/resolver-alias", 200, "{\"existe\":true,\"usuarioId\":\"" + rosa + "\"}");
    }

    private Http transferir(String monto, UUID clave) {
        return transferir("ALIAS", ALIAS, monto, clave);
    }

    private Http transferir(String tipo, String valor, String monto, UUID clave) {
        return enviar(
                persona,
                post("/billetera/transferencias"),
                clave,
                """
                {"cuentaOrigenId":"%s","destino":{"tipo":"%s","valor":"%s"},
                 "monto":{"monto":"%s","moneda":"BOB"},"concepto":"Para el almuerzo de Rosa"}"""
                        .formatted(billetera, tipo, valor, monto));
    }

    /** Un grupo con su billetera, que declara esa cuenta del plan (o ninguna). */
    private UUID grupoConBilletera(String cuentaDelPlan) {
        UUID obligacion = obligaciones.obligacionDeAporte(persona);
        UUID grupo = dslFixtura
                .fetchOne("SELECT grupo_id FROM aportes.obligacion_aporte WHERE id = ?", obligacion)
                .get(0, UUID.class);
        dslFixtura.execute(
                """
                INSERT INTO nucleo_financiero.cuenta_billetera
                    (id, numero_cuenta, tipo, politica_billetera_id, moneda, estado, nivel_debida_diligencia,
                     saldo_disponible, saldo_retenido, permite_saldo_negativo, fecha_apertura, version, grupo_id,
                     cuenta_contable_id)
                VALUES (gen_random_uuid(), ?, 'GRUPO', ?, 'BOB', 'ACTIVA', 'SIMPLIFICADA', 0, 0, false, now(), 0, ?,
                        (SELECT id FROM nucleo_financiero.cuenta_contable WHERE codigo = ?))
                """,
                "GRP-" + grupo.toString().substring(0, 12),
                fixtura.politica(),
                grupo,
                cuentaDelPlan);
        return grupo;
    }

    private UUID billeteraDe(UUID grupo) {
        return dslFixtura
                .fetchOne("SELECT id FROM nucleo_financiero.cuenta_billetera WHERE grupo_id = ?", grupo)
                .get(0, UUID.class);
    }

    /** Cada linea del asiento de esa transaccion: cuenta, lado, importe y billetera; el debe primero. */
    private List<String> lineas(UUID transaccion) {
        return dslFixtura
                .fetch(
                        """
                        SELECT c.codigo || ' ' || CASE WHEN m.debe > 0 THEN 'debe ' || m.debe ELSE 'haber ' || m.haber END
                               || ' ' || COALESCE(m.auxiliar_id::text, '-')
                          FROM nucleo_financiero.transaccion_billetera t
                          JOIN nucleo_financiero.movimiento_contable m ON m.asiento_id = t.asiento_contable_id
                          JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id
                         WHERE t.id = ? ORDER BY m.debe DESC
                        """,
                        transaccion)
                .getValues(0, String.class);
    }

    private int asientosDe(UUID transaccion) {
        return contar("SELECT count(*)::int FROM nucleo_financiero.asiento_contable WHERE origen_id = ?", transaccion);
    }

    private static UUID transaccionDe(Http r) {
        assertThat(r.estado()).as(r.crudo()).isEqualTo(201);
        return UUID.fromString(r.json().path("transaccionId").asText());
    }

    @Test
    @DisplayName(
            "Dada una transferencia entre dos personas · Cuando se ejecuta · Entonces nace con su asiento en el pasivo con usuarios · Y cada línea dice de qué billetera es")
    void entrePersonas() {
        UUID transaccion = transaccionDe(transferir("35.50", UUID.randomUUID()));

        String usuarios = FixturaDeEspejo.actual().codigoSaldoUsuarios();
        assertThat(lineas(transaccion))
                .containsExactly(usuarios + " debe 35.50 " + billetera, usuarios + " haber 35.50 " + destino);
        var glosa = dslFixtura
                .fetchOne("SELECT glosa FROM nucleo_financiero.asiento_contable WHERE origen_id = ?", transaccion)
                .get(0, String.class);
        assertThat(glosa)
                .as("lo que escribio la persona no llega al mayor")
                .isEqualTo("Transferencia entre billeteras");
        System.out.println("ASIENTO | transferencia 35.50 BOB -> " + lineas(transaccion));
    }

    @Test
    @DisplayName(
            "Dada una transferencia de una persona a un grupo · Cuando se ejecuta · Entonces el pasivo pasa de usuarios a la cuenta que declara la billetera del grupo")
    void aUnGrupo() {
        String delGrupo = "RG-" + UUID.randomUUID().toString().substring(0, 8);
        contable.cuentaDeMovimiento(delGrupo, "PASIVO", "ACREEDORA");
        UUID grupo = grupoConBilletera(delGrupo);
        UUID suBilletera = billeteraDe(grupo);

        UUID transaccion = transaccionDe(transferir("GRUPO", grupo.toString(), "20.00", UUID.randomUUID()));

        assertThat(lineas(transaccion))
                .containsExactly(
                        FixturaDeEspejo.actual().codigoSaldoUsuarios() + " debe 20.00 " + billetera,
                        delGrupo + " haber 20.00 " + suBilletera);
    }

    @Test
    @DisplayName("reintento · la misma clave, repetida o seis veces a la vez, deja una transferencia y un solo asiento")
    void unSoloAsiento() throws Exception {
        UUID clave = UUID.randomUUID();
        UUID una = transaccionDe(transferir("10.00", clave));
        assertThat(transaccionDe(transferir("10.00", clave))).isEqualTo(una);
        assertThat(asientosDe(una)).isEqualTo(1);

        UUID otraClave = UUID.randomUUID();
        try (var hilos = Executors.newFixedThreadPool(6)) {
            Callable<Http> pedido = () -> transferir("10.00", otraClave);
            var transacciones = hilos.invokeAll(java.util.Collections.nCopies(6, pedido)).stream()
                    .map(f -> {
                        try {
                            return transaccionDe(f.get());
                        } catch (Exception e) {
                            throw new IllegalStateException(e);
                        }
                    })
                    .distinct()
                    .toList();
            assertThat(transacciones).hasSize(1);
            assertThat(asientosDe(transacciones.get(0))).isEqualTo(1);
        }
        assertThat(saldos(billetera)).isEqualTo("980.00/0.00");
    }

    @Test
    @DisplayName("rechaza · sin cuenta del plan para una de las dos partes no se mueve plata (AP-CU24-02)")
    void sinCuentaDelPlan() {
        UUID grupo = grupoConBilletera(null);

        var r = transferir("GRUPO", grupo.toString(), "10.00", UUID.randomUUID());

        assertThat(r.codigo()).as(r.crudo()).isEqualTo("AP-CU24-02");
        assertThat(saldos(billeteraDe(grupo))).isEqualTo("0.00/0.00");
        assertThat(saldos(billetera)).isEqualTo("1000.00/0.00");
    }

    @Test
    @DisplayName(
            "compensa · el reverso escribe el contra-asiento: mismas cuentas y billeteras, con debe y haber al revés")
    void reverso() throws Exception {
        UUID transaccion = transaccionDe(transferir("40.00", UUID.randomUUID()));
        var solicitud = operador(
                "/billetera/reversos",
                """
                {"transaccionOriginalId":"%s","tipo":"ERROR_OPERATIVO","motivo":"Se envio a la persona equivocada"}"""
                        .formatted(transaccion));
        assertThat(solicitud.estado()).as(solicitud.crudo()).isEqualTo(201);
        var hecho = operador(
                "/billetera/reversos/" + solicitud.json().path("solicitudId").asText() + "/autorizacion", "{}");
        assertThat(hecho.estado()).as(hecho.crudo()).isEqualTo(201);

        UUID espejo = UUID.fromString(hecho.json().path("transaccionReversoId").asText());
        String usuarios = FixturaDeEspejo.actual().codigoSaldoUsuarios();
        assertThat(lineas(espejo))
                .containsExactly(usuarios + " debe 40.00 " + destino, usuarios + " haber 40.00 " + billetera);
        assertThat(saldos(billetera)).isEqualTo("1000.00/0.00");
    }

    private Http operador(String ruta, String cuerpo) throws Exception {
        var r = mvc.perform(post(ruta)
                        .contentType("application/json")
                        .content(cuerpo)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .with(Sesiones.enSesion(
                                fixtura.usuario(), UUID.randomUUID(), "BACKOFFICE", "REVERSO_AUTORIZAR")))
                .andReturn()
                .getResponse();
        return new Http(r.getStatus(), r.getContentAsString(StandardCharsets.UTF_8));
    }

    @Test
    @DisplayName(
            "rechaza por R-CTB-12: la base no deja nacer una transferencia sin asiento, aunque se escriba por fuera del servicio")
    void laBaseLoExige() {
        assertThat(
                        rechazaLaBase(
                                """
                        INSERT INTO nucleo_financiero.transaccion_billetera
                            (id, tipo, estado, moneda, monto_total, origen_tipo, origen_id, canal,
                             clave_idempotencia, hash_registro, ocurrida_en, registrada_en)
                        VALUES (gen_random_uuid(), 'TRANSFERENCIA_P2P', 'APLICADA', 'BOB', 10.00,
                                'TRANSFERENCIA_P2P', gen_random_uuid(), 'APP', 'sin-asiento',
                                repeat('a', 64), now(), now())
                        """))
                .contains("ck_transferencia_con_asiento");
    }
}
