package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.cumplimiento.aplicacion.CU41RegistrarPcc01;
import bo.aportaya.cumplimiento.aplicacion.RecibirOperacionUif.Resultado;
import bo.aportaya.cumplimiento.dominio.OperacionesDelLibro;
import bo.aportaya.cumplimiento.dominio.OperacionesDelLibro.LibroNoDisponible;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-41 y CU-42 disparados por operaciones confirmadas, sin que nadie llame al caso de uso a mano. */
class EvaluacionDeOperacionesRepositorioTest extends EscenarioDeUmbrales {

    @Test
    @DisplayName(
            "correcto: tres cargas que suman 1.050 en tres dias dejan un PCC-01 por la tercera, pendiente de declaracion")
    void acumulaCargas() {
        avisar(confirmar("RECARGA", "400.00", 0));
        avisar(confirmar("RECARGA", "300.00", 1));
        UUID tercera = confirmar("RECARGA", "350.00", 2);
        assertThat(avisar(tercera)).isEqualTo(Resultado.EVALUADA);

        assertThat(registradas("PCC-01")).containsExactly(tercera);
        var fila = dslFixtura.fetchOne(
                "SELECT * FROM cumplimiento.registro_operacion_relevante WHERE transaccion_id = ?", tercera);
        assertThat(fila.get("monto_acumulado_ventana", BigDecimal.class)).isEqualByComparingTo("1050.00");
        assertThat(fila.get("ventana_desde").toString()).isEqualTo(DIA.toString());
        assertThat(fila.get("ventana_hasta").toString())
                .isEqualTo(DIA.plusDays(2).toString());
        assertThat(fila.get("periodo_remision", String.class)).isEqualTo("2026-11");
        assertThat(fila.get("exento", Boolean.class)).isFalse();
        assertThat(fila.get("motivo_exencion", String.class)).isEqualTo(CU41RegistrarPcc01.DECLARACION_PENDIENTE);
        assertThat(faltantes()).isZero();
    }

    @Test
    @DisplayName("correcto: carga y retiro suman en conjunto (art. 52 I i)")
    void cargaYRetiroSumanJuntos() {
        avisar(confirmar("RECARGA", "900.00", 0));
        UUID retiro = confirmar("RETIRO", "150.00", 1);
        avisar(retiro);
        assertThat(registradas("PCC-01")).containsExactly(retiro);
        assertThat(faltantes()).isZero();
    }

    @Test
    @DisplayName("limite: justo 1.000,00 alcanza, 999,99 no; la siguiente al cruce empieza una ventana nueva")
    void bordeDelUmbralYReinicio() {
        avisar(confirmar("RECARGA", "999.99", 0));
        assertThat(registradas("PCC-01")).isEmpty();
        UUID cruce = confirmar("RECARGA", "0.01", 0);
        avisar(cruce);
        avisar(confirmar("RECARGA", "600.00", 0));
        assertThat(registradas("PCC-01")).containsExactly(cruce);
        UUID segundoCruce = confirmar("RECARGA", "400.00", 1);
        avisar(segundoCruce);
        assertThat(registradas("PCC-01")).containsExactly(cruce, segundoCruce);
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM cumplimiento.registro_operacion_relevante b
                          JOIN cumplimiento.registro_operacion_relevante a ON a.id = b.operacion_inicio_ventana_id
                         WHERE b.transaccion_id = ? AND a.transaccion_id = ?
                        """,
                        segundoCruce,
                        cruce))
                .isEqualTo(1);
        assertThat(faltantes()).isZero();
    }

    @Test
    @DisplayName("correcto: transferencias acumuladas dejan ROG-03 y las cargas no se mezclan con ellas")
    void transferencias() {
        avisar(confirmar("RECARGA", "900.00", 0));
        avisar(confirmar("TRANSFERENCIA_P2P", "600.00", 0));
        UUID aporte = confirmar("APORTE_A_GRUPO", "400.00", 1);
        avisar(aporte);
        assertThat(registradas("ROG-03")).containsExactly(aporte);
        assertThat(registradas("PCC-01")).isEmpty();
    }

    @Test
    @DisplayName("limite: una electronica de 2.000 se informa sola y no suma con las menores (art. 53 I c y d)")
    void electronicas() {
        UUID grande = confirmar("ENTREGA_DE_FONDO", "9000.00", 0);
        avisar(grande);
        for (int i = 1; i <= 5; i++) {
            avisar(confirmar("COMPRA_A_ALIADO", "1900.00", i));
        }
        assertThat(registradas("ROG-03")).containsExactly(grande);
        UUID sexta = confirmar("COMPRA_A_ALIADO", "500.00", 6);
        avisar(sexta);
        assertThat(registradas("ROG-03")).containsExactly(grande, sexta);
        assertThat(faltantes()).isZero();
    }

    @Test
    @DisplayName("evento duplicado: el mismo aviso y otro aviso de la misma operacion dejan un solo registro")
    void repetido() {
        UUID carga = confirmar("RECARGA", "1500.00", 0);
        var aviso = aviso(carga);
        assertThat(recibir.recibir(aviso)).isEqualTo(Resultado.EVALUADA);
        assertThat(recibir.recibir(aviso)).isEqualTo(Resultado.DUPLICADO);
        assertThat(avisar(carga)).isEqualTo(Resultado.YA_ESTABA);
        assertThat(registradas("PCC-01")).containsExactly(carga);
    }

    @Test
    @DisplayName(
            "fuera de orden: una pagada el lunes y confirmada el miercoles hace registrar la del martes, ya medida")
    void confirmadaTarde() {
        UUID martes = confirmar("RECARGA", "600.00", 1);
        avisar(martes);
        assertThat(registradas("PCC-01")).isEmpty();

        UUID lunes = confirmar("RECARGA", "600.00", 0);
        avisar(lunes);

        assertThat(registradas("PCC-01")).containsExactly(martes);
        assertThat(faltantes()).isZero();
    }

    @Test
    @DisplayName(
            "fuera de orden: el aviso de la ultima completa la ventana y se registra la que alcanza el umbral, una vez")
    void tardio() {
        UUID primera = confirmar("RECARGA", "600.00", 0);
        UUID segunda = confirmar("RECARGA", "500.00", 1);
        UUID tercera = confirmar("RECARGA", "100.00", 2);
        avisar(tercera);
        assertThat(registradas("PCC-01")).containsExactly(segunda);
        avisar(segunda);
        avisar(primera);
        assertThat(registradas("PCC-01")).containsExactly(segunda);
        assertThat(faltantes()).isZero();
    }

    @Test
    @DisplayName("limite: el dia y el mes son los de La Paz, no los de UTC")
    void diaDeLaPaz() {
        // 1 de diciembre 02:00 UTC es 30 de noviembre 22:00 en La Paz.
        UUID carga = confirmar("RECARGA", "1000.00", "USD", OffsetDateTime.of(2026, 12, 1, 2, 0, 0, 0, ZoneOffset.UTC));
        avisar(carga);
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM cumplimiento.registro_operacion_relevante
                         WHERE transaccion_id = ? AND periodo_remision = '2026-11' AND ventana_hasta = DATE '2026-11-30'
                        """,
                        carga))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("reverso: entra como operacion propia y el registro de la original no cambia")
    void reverso() {
        UUID carga = confirmar("RECARGA", "1000.00", 0);
        avisar(carga);
        UUID reverso = confirmar("REVERSO", "1000.00", 1);
        assertThat(avisar(reverso)).isEqualTo(Resultado.EVALUADA);
        assertThat(registradas("PCC-01")).containsExactly(carga);
        assertThat(estado(reverso)).isEqualTo("EVALUADA");
    }

    @Test
    @DisplayName("correcto: en bolivianos guarda la cotizacion de ese dia y con ella convierte (R-UIF-04)")
    void enBolivianos() {
        cotizacion("2026-11-01", "0.100000");
        cotizacion("2026-11-11", "0.200000");
        UUID antes = confirmar("RECARGA", "9999.00", "BOB", mediodia(0));
        avisar(antes);
        assertThat(registradas("PCC-01")).isEmpty();
        UUID despues = confirmar("RECARGA", "100.00", "BOB", mediodia(1));
        avisar(despues);
        assertThat(registradas("PCC-01")).containsExactly(despues);
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM cumplimiento.registro_operacion_relevante
                         WHERE transaccion_id = ? AND tipo_cambio_aplicado = 0.2 AND monto_equivalente_usd = 20
                           AND monto_acumulado_ventana = 1019.90
                        """,
                        despues))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("invalido: sin cotizacion queda pendiente, no se da por no alcanzada, y al cargarla se registra")
    void sinCotizacion() {
        UUID carga = confirmar("RECARGA", "9000.00", "BOB", mediodia(0));
        assertThat(avisar(carga)).isEqualTo(Resultado.PENDIENTE);
        assertThat(estado(carga)).isEqualTo("PENDIENTE_TIPO_CAMBIO");
        cotizacion("2026-11-01", "0.143678");
        puestaAlDia().ejecutar();
        assertThat(estado(carga)).isEqualTo("EVALUADA");
        assertThat(registradas("PCC-01")).containsExactly(carga);
    }

    @Test
    @DisplayName("invalido: sin un umbral que rija ese dia queda pendiente con su motivo")
    void sinUmbral() {
        dslFixtura.execute("UPDATE catalogo.umbral_reporte_uif SET vigente_desde = DATE '2026-12-01' WHERE activo");
        UUID carga = confirmar("RECARGA", "9000.00", 0);
        assertThat(avisar(carga)).isEqualTo(Resultado.PENDIENTE);
        assertThat(estado(carga)).isEqualTo("PENDIENTE_UMBRAL");
    }

    @Test
    @DisplayName("limite: una operacion sin persona titular se guarda como tal y no genera formulario")
    void sinTitular() {
        UUID id = confirmar("RECARGA", "9000.00", 0);
        var o = libro.operaciones.get(id);
        libro.operaciones.put(
                id,
                new OperacionesDelLibro.Operacion(
                        id, o.secuencia(), o.tipo(), Optional.empty(), o.monto(), o.moneda(), o.ocurridaEn()));
        assertThat(avisar(id)).isEqualTo(Resultado.SIN_TITULAR);
        assertThat(estado(id)).isEqualTo("SIN_TITULAR");
        assertThat(registradas("PCC-01")).isEmpty();
    }

    @Test
    @DisplayName("caida del dependido: con el libro caido el aviso no se consume y despues se evalua")
    void libroCaido() {
        UUID carga = confirmar("RECARGA", "1500.00", 0);
        var aviso = aviso(carga);
        libro.caido = true;
        assertThatThrownBy(() -> recibir.recibir(aviso)).isInstanceOf(LibroNoDisponible.class);
        assertThat(estado(carga)).isEqualTo("NO_LLEGO");
        libro.caido = false;
        assertThat(recibir.recibir(aviso)).isEqualTo(Resultado.EVALUADA);
        assertThat(registradas("PCC-01")).containsExactly(carga);
    }

    static void cotizacion(String fecha, String valor) {
        dslFixtura.execute(
                """
                INSERT INTO catalogo.tipo_cambio
                    (id, moneda_origen, moneda_destino, fecha, tipo_cambio, fuente, cargado_en)
                VALUES (gen_random_uuid(), 'BOB', 'USD', ?::date, ?::numeric, 'MANUAL', now())
                """,
                fecha,
                valor);
    }
}
