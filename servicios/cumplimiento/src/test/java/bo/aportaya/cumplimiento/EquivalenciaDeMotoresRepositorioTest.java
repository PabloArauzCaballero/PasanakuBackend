package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.cumplimiento.dominio.OperacionesDelLibro;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * El cambio de motor no deja ninguna operacion sin ver: lo que registraba el de la base lo registra el de cumplimiento,
 * incluidas las que se confirman mientras ninguno de los dos corre. El anterior es una copia congelada
 * ({@code uif/motor-anterior.sql}) que se instala solo en esta prueba.
 */
class EquivalenciaDeMotoresRepositorioTest extends EscenarioDeUmbrales {

    private static final String[] TIPOS = {
        "RECARGA",
        "RETIRO",
        "TRANSFERENCIA_P2P",
        "APORTE_A_GRUPO",
        "ENTREGA_DE_FONDO",
        "COMPRA_A_ALIADO",
        "DEVOLUCION",
        "REVERSO",
        "COBRO_COMISION",
        "INVERSION",
        "RESCATE_INVERSION",
        "COBERTURA_GARANTIA",
        "COBRO_IMPUESTO",
        "COMPRA_EN_MERCADO",
        "RECARGO_MORA",
        "REPOSICION_GARANTIA",
        "AJUSTE_OPERATIVO"
    };

    @BeforeEach
    void instalarElAnterior() throws IOException {
        try (var recurso = getClass().getResourceAsStream("/uif/motor-anterior.sql")) {
            dslFixtura.execute(new String(recurso.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    @AfterEach
    void retirarlo() {
        for (String pieza : List.of(
                "DROP TRIGGER IF EXISTS tg_movimiento_umbrales_uif ON nucleo_financiero.movimiento_billetera",
                "DROP FUNCTION IF EXISTS fn_uif_disparar_registro()",
                "DROP FUNCTION IF EXISTS fn_uif_registrar_operacion(UUID)",
                "DROP FUNCTION IF EXISTS fn_uif_acumulado(UUID, UUID, DATE, BIGINT)",
                "DROP FUNCTION IF EXISTS fn_uif_titular(UUID)",
                "DROP FUNCTION IF EXISTS fn_fx_a_usd(NUMERIC, CHAR, DATE)")) {
            dslFixtura.execute(pieza);
        }
    }

    @Test
    @DisplayName("toda operacion que registraba el motor anterior, de cualquier tipo del libro, la registra el nuevo")
    void mismasOperaciones() {
        List<UUID> todas = new ArrayList<>();
        for (int i = 0; i < TIPOS.length; i++) {
            // Cada tipo en su propia ventana, para comparar cruces y no arrastres entre tipos del mismo concepto.
            usuario = fixtura.usuario();
            cuenta = uif.cuentaBilletera(usuario, "USD");
            todas.add(confirmar(TIPOS[i], "600.00", 0));
            todas.add(confirmar(TIPOS[i], "2500.00", 1));
        }
        var delAnterior = registros(todas);
        assertThat(delAnterior).as("el anterior corrio de verdad").hasSizeGreaterThanOrEqualTo(TIPOS.length);

        // El nuevo parte sin saber nada de lo que registro el otro: se compara contra copias de las mismas operaciones.
        retirarlo();
        List<UUID> copias = new ArrayList<>();
        for (String tipo : TIPOS) {
            usuario = fixtura.usuario();
            cuenta = uif.cuentaBilletera(usuario, "USD");
            copias.add(confirmar(tipo, "600.00", 0));
            copias.add(confirmar(tipo, "2500.00", 1));
        }
        puestaAlDia().ejecutar();
        for (int i = 0; i < todas.size(); i++) {
            assertThat(estado(copias.get(i))).isEqualTo("EVALUADA");
            assertThat(formularios(copias.get(i)))
                    .as("%s, operacion %d", TIPOS[i / 2], i % 2)
                    .containsAll(formularios(todas.get(i)));
        }
        assertThat(faltantes()).isZero();
    }

    @Test
    @DisplayName("durante el cambio: antes, en el medio sin ningun motor y despues, no falta ni se repite ninguna")
    void duranteElCambio() {
        // 1. Corre el anterior y registra su cruce.
        UUID a1 = confirmar("RECARGA", "600.00", 0);
        UUID a2 = confirmar("RECARGA", "500.00", 0);
        assertThat(registradas("PCC-01")).containsExactly(a2);
        // 2. Ya no corre el anterior y el nuevo todavia no: nadie avisa.
        retirarlo();
        UUID b1 = confirmar("RECARGA", "700.00", 1);
        UUID b2 = confirmar("RECARGA", "400.00", 1);
        // 3. Entra el nuevo: un aviso normal llega antes de que la puesta al dia recorra lo anterior.
        UUID c1 = confirmar("RECARGA", "900.00", 2);
        avisar(c1);
        puestaAlDia().ejecutar();

        for (UUID id : List.of(a1, a2, b1, b2, c1)) {
            assertThat(estado(id)).isEqualTo("EVALUADA");
        }
        assertThat(registradas("PCC-01")).containsExactly(a2, b2);
        assertThat(faltantes()).isZero();
        assertThat(puestaAlDia().ejecutar().recuperadas()).isZero();
        assertThat(registradas("PCC-01")).containsExactly(a2, b2);
    }

    @Test
    @DisplayName("sin persona titular ninguno de los dos registra, y el nuevo deja constancia de que la vio")
    void sinTitular() {
        UUID id = confirmar("RECARGA", "5000.00", 0);
        retirarlo();
        var o = libro.operaciones.get(id);
        libro.operaciones.put(
                id,
                new OperacionesDelLibro.Operacion(
                        id, o.secuencia(), o.tipo(), Optional.empty(), o.monto(), o.moneda(), o.ocurridaEn()));
        puestaAlDia().ejecutar();
        assertThat(estado(id)).isEqualTo("SIN_TITULAR");
    }

    private static List<String> registros(List<UUID> transacciones) {
        return transacciones.stream().flatMap(t -> formularios(t).stream()).toList();
    }

    private static List<String> formularios(UUID transaccion) {
        return dslFixtura
                .fetch(
                        """
                        SELECT formulario || CASE WHEN es_acumulada THEN ' acumulado' ELSE '' END
                          FROM cumplimiento.registro_operacion_relevante WHERE transaccion_id = ? ORDER BY 1
                        """,
                        transaccion)
                .getValues(0, String.class);
    }
}
