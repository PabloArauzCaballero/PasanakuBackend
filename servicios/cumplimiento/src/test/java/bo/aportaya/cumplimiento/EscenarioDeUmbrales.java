package bo.aportaya.cumplimiento;

import bo.aportaya.cumplimiento.aplicacion.EvaluarOperacionUif;
import bo.aportaya.cumplimiento.aplicacion.MedirVentanasUif;
import bo.aportaya.cumplimiento.aplicacion.PonerAlDiaOperacionesUif;
import bo.aportaya.cumplimiento.aplicacion.RecibirOperacionUif;
import bo.aportaya.cumplimiento.aplicacion.RecibirOperacionUif.AvisoDeOperacion;
import bo.aportaya.cumplimiento.dominio.OperacionesDelLibro;
import bo.aportaya.cumplimiento.infraestructura.CotizacionDelDolarRepositorio;
import bo.aportaya.cumplimiento.infraestructura.MedicionCorregidaRepositorio;
import bo.aportaya.cumplimiento.infraestructura.OperacionEvaluadaRepositorio;
import bo.aportaya.cumplimiento.infraestructura.OperacionRelevanteRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

/**
 * El motor de umbrales contra la base real, con {@code svc_cumplimiento} y RLS, y los umbrales de la semilla.
 *
 * <p>El libro es un doble declarado (regla 65) del contrato 3.28.0 de nucleo-financiero: guarda las mismas transacciones que
 * la fixtura escribe en su base y puede estar caido. El adaptador HTTP y Kafka se prueban aparte.
 */
abstract class EscenarioDeUmbrales extends BaseDeCumplimiento {

    /** Mediodia de La Paz de un dia habil cualquiera, siempre en el pasado y dentro de un mismo mes. */
    static final LocalDate DIA = LocalDate.of(2026, 11, 10);

    static final class LibroDeEnsayo implements OperacionesDelLibro {
        final Map<UUID, Operacion> operaciones = new LinkedHashMap<>();
        boolean caido;

        @Override
        public Optional<Operacion> ver(UUID id) {
            exigirVivo();
            return Optional.ofNullable(operaciones.get(id));
        }

        @Override
        public List<Operacion> despuesDe(long secuencia, int limite) {
            exigirVivo();
            return operaciones.values().stream()
                    .filter(o -> o.secuencia() > secuencia)
                    .sorted(java.util.Comparator.comparingLong(Operacion::secuencia))
                    .limit(limite)
                    .toList();
        }

        @Override
        public List<Operacion> deLaPersona(UUID titularId, OffsetDateTime desde) {
            return despuesDe(0, Integer.MAX_VALUE).stream()
                    .filter(o -> o.titularId().filter(titularId::equals).isPresent())
                    .filter(o -> !o.ocurridaEn().isBefore(desde))
                    .toList();
        }

        private void exigirVivo() {
            if (caido) {
                throw new LibroNoDisponible("caido a proposito");
            }
        }
    }

    protected LibroDeEnsayo libro;
    protected RecibirOperacionUif recibir;
    protected EvaluarOperacionUif motor;
    protected UUID usuario;
    protected UUID cuenta;
    protected UUID cuentaBob;

    @BeforeEach
    void armarMotor() {
        dslFixtura.execute("DELETE FROM catalogo.tipo_cambio");
        SemillaDeUmbrales.encenderLosDelMotor();
        // La puesta al dia recorre todo lo evaluado: cada prueba empieza sin filas ajenas.
        dslFixtura.execute("DELETE FROM cumplimiento.operacion_evaluada_uif");
        usuario = fixtura.usuario();
        cuenta = uif.cuentaBilletera(usuario, "USD");
        cuentaBob = uif.cuentaBilletera(usuario, "BOB");
        libro = new LibroDeEnsayo();
        // Las pruebas del mecanismo usan una ventana de 5 dias; la configurada es 0 (decision 38).
        motorConVigencia(5);
    }

    protected void motorConVigencia(int dias) {
        var datos = new Datos(dsl);
        motor = new EvaluarOperacionUif(
                datos,
                new OperacionEvaluadaRepositorio(),
                new CotizacionDelDolarRepositorio(dias),
                new OperacionRelevanteRepositorio(),
                new MedicionCorregidaRepositorio(),
                new MedirVentanasUif(
                        new OperacionEvaluadaRepositorio(),
                        new OperacionRelevanteRepositorio(),
                        new MedicionCorregidaRepositorio(),
                        pccCU,
                        rogCU),
                Reloj.delSistema());
        recibir = new RecibirOperacionUif(datos, transaccion, libro, new OperacionEvaluadaRepositorio(), motor);
    }

    @AfterEach
    void apagarUmbrales() {
        SemillaDeUmbrales.apagar();
    }

    /** Una cotizacion del catalogo: cuantos bolivianos vale un dolar. Los valores son sinteticos. */
    protected static void cotizacion(String fecha, String bolivianosPorDolar) {
        cotizacion(fecha, bolivianosPorDolar, "MANUAL");
    }

    protected static void cotizacion(String fecha, String bolivianosPorDolar, String fuente) {
        dslFixtura.execute(
                """
                INSERT INTO catalogo.tipo_cambio
                    (id, moneda_origen, moneda_destino, fecha, tipo_cambio, fuente, fuente_url, cargado_en)
                VALUES (gen_random_uuid(), 'USD', 'BOB', ?::date, ?::numeric, ?, 'https://ejemplo.invalid/', now())
                """,
                fecha,
                bolivianosPorDolar,
                fuente);
    }

    protected PonerAlDiaOperacionesUif puestaAlDia() {
        return new PonerAlDiaOperacionesUif(
                new Datos(dsl),
                transaccion,
                libro,
                new OperacionEvaluadaRepositorio(),
                new MedicionCorregidaRepositorio(),
                motor,
                Reloj.delSistema(),
                5,
                Duration.ofMinutes(15),
                2,
                50);
    }

    protected static OffsetDateTime mediodia(int dia) {
        return OffsetDateTime.of(DIA.plusDays(dia).atTime(16, 0), ZoneOffset.UTC);
    }

    /** La operacion queda confirmada en el libro; que llegue el aviso es otra cosa. */
    protected UUID confirmar(String tipo, String monto, String moneda, OffsetDateTime cuando) {
        UUID id = uif.transaccionAplicada("USD".equals(moneda) ? cuenta : cuentaBob, monto, moneda, tipo, cuando);
        long secuencia = dslFixtura
                .fetchOne("SELECT secuencia FROM nucleo_financiero.transaccion_billetera WHERE id = ?", id)
                .get(0, Long.class);
        libro.operaciones.put(
                id,
                new OperacionesDelLibro.Operacion(
                        id, secuencia, tipo, Optional.of(usuario), new BigDecimal(monto), moneda, cuando));
        return id;
    }

    protected UUID confirmar(String tipo, String monto, int dia) {
        return confirmar(tipo, monto, "USD", mediodia(dia));
    }

    protected static AvisoDeOperacion aviso(UUID transaccionId) {
        return new AvisoDeOperacion(UUID.randomUUID(), UUID.randomUUID(), transaccionId);
    }

    protected RecibirOperacionUif.Resultado avisar(UUID transaccionId) {
        return recibir.recibir(aviso(transaccionId));
    }

    /** Transacciones con registro de esta persona, en el orden de la operacion. */
    protected List<UUID> registradas(String formulario) {
        return new ArrayList<>(dslFixtura
                .fetch(
                        """
                        SELECT transaccion_id FROM cumplimiento.registro_operacion_relevante
                         WHERE usuario_id = ? AND formulario = ? ORDER BY fecha_operacion, registrada_en
                        """,
                        usuario,
                        formulario)
                .getValues(0, UUID.class));
    }

    protected String estado(UUID transaccionId) {
        var fila = dslFixtura.fetchOne(
                "SELECT estado FROM cumplimiento.operacion_evaluada_uif WHERE transaccion_id = ?", transaccionId);
        return fila == null ? "NO_LLEGO" : fila.get(0, String.class);
    }

    protected int faltantes() {
        return dslFixtura
                .fetchOne(
                        "SELECT count(*)::int FROM cumplimiento.fn_uif_formularios_faltantes(?::date, ?::date)",
                        DIA.minusDays(20),
                        DIA.plusDays(20))
                .get(0, Integer.class);
    }
}
