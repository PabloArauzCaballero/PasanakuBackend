package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** ALR-61 y ALR-62 sobre la base real, con el rol que las consulta ({@code rol_alarmas}). */
class CU21PagoAutomaticoAlarmasTest extends BaseDePagoAutomatico {

    private static final AtomicInteger SERIE = new AtomicInteger();

    /** Uno distinto y posterior para cada prueba: las constancias no se borran, y con un dia al azar dos podian coincidir. */
    private final LocalDate dia = LocalDate.of(2040, 1, 1).plusDays(10L * SERIE.incrementAndGet());

    @AfterEach
    void borrarLosDebitos() {
        dslFixtura.execute(
                "DELETE FROM nucleo_financiero.evento_dominio WHERE tipo = 'nucleo_financiero.aporte_aplicado'");
    }

    @Test
    @DisplayName(
            "cuadre · ALR-62 · suena por las cuotas que la última corrida no pudo pedir y calla cuando otra las pide")
    void sinPedir() {
        encendidaDesde(dia.minusDays(1));
        corrida(dia, "00:30", true, 3, 2);
        assertThat(alarma(dia, "02:00")).containsExactly("SIN_PEDIR 5");

        corrida(dia, "03:30", true, 0, 0);
        assertThat(alarma(dia, "04:00")).isEmpty();
    }

    @Test
    @DisplayName(
            "cuadre · ALR-62 · suena si falta la corrida de hoy, aunque la de ayer haya salido bien; un reinicio no la apaga")
    void sinCorrida() {
        encendidaDesde(dia.minusDays(3));
        corrida(dia.minusDays(1), "21:30", true, 0, 0);

        assertThat(alarma(dia, "00:45")).as("todavia no le toca").isEmpty();
        assertThat(alarma(dia, "01:00")).containsExactly("SIN_CORRIDA 1");
        assertThat(alarma(dia, "23:59")).containsExactly("SIN_CORRIDA 1");

        corrida(dia, "03:30", true, 0, 0);
        assertThat(alarma(dia, "04:00")).isEmpty();
    }

    @Test
    @DisplayName("cuadre · ALR-62 · lo que quedó sin pedir ayer sigue sonando hasta la corrida de hoy")
    void deUnDiaParaElOtro() {
        encendidaDesde(dia.minusDays(3));
        corrida(dia.minusDays(1), "21:30", true, 1, 0);

        assertThat(alarma(dia, "00:10")).containsExactly("SIN_PEDIR 1");
    }

    @Test
    @DisplayName("cuadre · ALR-62 · suena si la corrida se cortó, aunque no haya contado ninguna cuota")
    void seCorto() {
        encendidaDesde(dia.minusDays(1));
        corrida(dia, "00:30", false, 0, 0);

        assertThat(alarma(dia, "01:00")).containsExactly("SIN_TERMINAR 1");
    }

    @Test
    @DisplayName("cuadre · ALR-62 · calla mientras la corrida trabaja; si pasa una hora y no cerró, suena")
    void trabajando() {
        encendidaDesde(dia.minusDays(1));
        UUID larga = empieza(dia, "00:30");
        assertThat(alarma(dia, "01:00")).as("no falta: esta trabajando").isEmpty();
        assertThat(alarma(dia, "01:31")).containsExactly("SIN_TERMINAR 1");

        cierra(larga, dia, "01:40", true, 0, 0);
        assertThat(alarma(dia, "01:41")).isEmpty();
    }

    @Test
    @DisplayName(
            "cuadre · ALR-62 · la que perdió el candado no cuenta si otra terminó después de que esa empezó; si no, sí")
    void perdioElCandado() {
        encendidaDesde(dia.minusDays(1));
        corrida(dia, "00:20", true, 0, 0);
        UUID perdio = empieza(dia, "00:30");
        UUID otra = empieza(dia, "00:41");
        cierra(perdio, dia, "00:45", false, 2, 0);
        assertThat(alarma(dia, "00:46")).as("la otra todavia no termino").contains("SIN_TERMINAR 1", "SIN_PEDIR 2");

        cierra(otra, dia, "00:50", true, 0, 0);
        assertThat(alarma(dia, "00:51")).isEmpty();

        // Tambien si la que perdio el candado se entera despues de que la otra termino.
        UUID segunda = empieza(dia, "03:30");
        corrida(dia, "03:41", true, 0, 0);
        cierra(segunda, dia, "03:45", false, 1, 0);
        assertThat(alarma(dia, "03:46")).isEmpty();
    }

    @Test
    @DisplayName(
            "cuadre · ALR-62 · con la función apagada no queda nadie encendido, y lo que quedó sin pedir deja de contar enseguida")
    void seApaga() {
        UUID participante = encendidaDesde(dia.minusDays(1));
        corrida(dia, "00:30", false, 1, 0);
        assertThat(alarma(dia, "02:00")).as("dia %s", dia).containsExactlyInAnyOrder("SIN_TERMINAR 1", "SIN_PEDIR 1");

        dslFixtura.execute(
                "UPDATE aportes.preferencia_pago_automatico SET activo = false WHERE participante_id = ?",
                participante);
        assertThat(alarma(dia, "02:00")).isEmpty();
    }

    @Test
    @DisplayName(
            "cuadre · ALR-62 · calla apagado, sin nadie encendido, o si lo encendieron después de la hora de la corrida")
    void calla() {
        assertThat(alarma(dia, "10:00")).as("nadie encendido").isEmpty();

        UUID participante = encendidaDesde(dia);
        assertThat(alarma(dia, "10:00")).as("lo encendio a las 09:00 de hoy").isEmpty();

        dslFixtura.execute(
                "UPDATE aportes.preferencia_pago_automatico SET activo = false WHERE participante_id = ?",
                participante);
        assertThat(alarma(dia.plusDays(5), "10:00")).as("apagado").isEmpty();
    }

    @Test
    @DisplayName(
            "cuadre · ALR-61 · cuenta el débito de un pago rechazado y el de un pago que no existe; el de una cuota pagada, no; al revertirse deja de contar")
    void debitosSinCuota() {
        var pagada = encendida(fixtura.usuario(), 0);
        var rechazada = encendida(fixtura.usuario(), 0);
        correr();
        debito(pagada.id(), elPago(pagada.id()), true);
        debito(rechazada.id(), elPago(rechazada.id()), false);
        debitado(elPago(pagada.id()));
        assertThat(debitos()).isEmpty();

        UUID transaccion = debitado(elPago(rechazada.id()));
        debitado(UUID.randomUUID());
        assertThat(debitos()).containsExactlyInAnyOrder("RECHAZADO 1", "SIN_PAGO 1");

        UUID reverso = reverso(transaccion, null);
        assertThat(debitos()).as("autorizado, pero la plata no volvio").contains("RECHAZADO 1");
        borrarReverso(reverso);
        reverso = reverso(transaccion, UUID.randomUUID());
        assertThat(debitos()).containsExactly("SIN_PAGO 1");
        borrarReverso(reverso);
    }

    /** Lo que deja nucleo-financiero al debitar. */
    private UUID debitado(UUID pago) {
        UUID transaccion = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO nucleo_financiero.evento_dominio (id, tipo, agregado, agregado_id, payload, correlation_id)
                VALUES (gen_random_uuid(), 'nucleo_financiero.aporte_aplicado', 'obligacion_aporte', gen_random_uuid(),
                        jsonb_build_object('pagoId', ?::text, 'transaccionId', ?::text), gen_random_uuid())
                """,
                pago.toString(),
                transaccion.toString());
        return transaccion;
    }

    /** Sin las transacciones de verdad: la funcion solo mira el expediente del reverso. */
    private UUID reverso(UUID original, UUID volvio) {
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                """
                DO $$ BEGIN SET LOCAL session_replication_role = replica;
                  INSERT INTO nucleo_financiero.reverso_transaccion
                      (id, transaccion_original_id, transaccion_reverso_id, autorizada_por, tipo, motivo, monto_reversado, estado, ejecutada_en)
                  VALUES ('%s', '%s', %s, gen_random_uuid(), 'ERROR_OPERATIVO', 'prueba', 100, 'EJECUTADO', now()); END $$"""
                        .formatted(id, original, volvio == null ? "NULL" : "'" + volvio + "'"));
        return id;
    }

    private void borrarReverso(UUID id) {
        dslFixtura.execute(
                """
                DO $$ BEGIN SET LOCAL session_replication_role = replica;
                  DELETE FROM nucleo_financiero.reverso_transaccion WHERE id = '%s'; END $$"""
                        .formatted(id));
    }

    private UUID encendidaDesde(LocalDate cuando) {
        var o = encendida(fixtura.usuario(), 0);
        dslFixtura.execute(
                "UPDATE aportes.preferencia_pago_automatico SET actualizado_en = ?::timestamptz WHERE participante_id = ?",
                aLas(cuando, "09:00"),
                o.participanteId());
        return o.participanteId();
    }

    /** Una corrida que empieza y cierra a la misma hora. */
    private void corrida(LocalDate dia, String hora, boolean terminada, int sinDatos, int fallidas) {
        cierra(empieza(dia, hora), dia, hora, terminada, sinDatos, fallidas);
    }

    private UUID empieza(LocalDate dia, String hora) {
        return constancia(null, dia, hora, false, 0, 0);
    }

    private void cierra(UUID inicio, LocalDate dia, String hora, boolean terminada, int sinDatos, int fallidas) {
        constancia(inicio, dia, hora, terminada, sinDatos, fallidas);
    }

    private UUID constancia(UUID inicio, LocalDate dia, String hora, boolean terminada, int sinDatos, int fallidas) {
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO aportes.corrida_pago_automatico
                    (id, inicio_id, dia, corrida_en, terminada, pedidas, no_corresponde, sin_datos, fallidas)
                VALUES (?, ?, ?, ?::timestamptz, ?, 0, 0, ?, ?)
                """,
                id,
                inicio,
                dia,
                aLas(dia, hora),
                terminada,
                sinDatos,
                fallidas);
        return id;
    }

    private static OffsetDateTime aLas(LocalDate dia, String horaDeLaPaz) {
        return dia.atTime(java.time.LocalTime.parse(horaDeLaPaz)).atOffset(ZoneOffset.ofHours(-4));
    }

    private List<String> alarma(LocalDate dia, String hora) {
        return comoAlarmas(
                "SELECT motivo || ' ' || cuantas FROM aportes.fn_ops_pago_automatico(?::timestamptz)", aLas(dia, hora));
    }

    private List<String> debitos() {
        return comoAlarmas("SELECT motivo || ' ' || cuantos FROM aportes.fn_ops_debitos_sin_cuota()");
    }

    private List<String> comoAlarmas(String sql, Object... valores) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE rol_alarmas");
            return dsl.fetch(sql, valores).getValues(0, String.class);
        });
    }
}
