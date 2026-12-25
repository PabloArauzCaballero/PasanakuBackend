package bo.aportaya.cumplimiento.aplicacion;

import bo.aportaya.cumplimiento.aplicacion.CU41RegistrarPcc01.EntradaUmbral;
import bo.aportaya.cumplimiento.dominio.ConceptoRog;
import bo.aportaya.cumplimiento.dominio.CotizacionDelDolar.EnDolares;
import bo.aportaya.cumplimiento.dominio.OperacionesDelLibro.Operacion;
import bo.aportaya.cumplimiento.dominio.VentanaDeAcumulacion;
import bo.aportaya.cumplimiento.infraestructura.CotizacionDelDolarRepositorio;
import bo.aportaya.cumplimiento.infraestructura.OperacionEvaluadaRepositorio;
import bo.aportaya.cumplimiento.infraestructura.OperacionEvaluadaRepositorio.Medida;
import bo.aportaya.cumplimiento.infraestructura.OperacionEvaluadaRepositorio.Resultado;
import bo.aportaya.cumplimiento.infraestructura.OperacionRelevanteRepositorio;
import bo.aportaya.cumplimiento.infraestructura.OperacionRelevanteRepositorio.Umbral;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * El motor de umbrales: mide una operacion confirmada y dispara CU-41 y CU-42 cuando corresponde.
 *
 * <p>Repetir es inocuo: la fila de {@code operacion_evaluada_uif} es unica por transaccion y el registro lo es por
 * transaccion y umbral (R-UIF-13). El orden de llegada no importa: al entrar una operacion tardia se vuelven a medir las
 * posteriores cuya ventana la incluye. Dos simultaneas de la misma persona se evaluan de a una.
 *
 * <p>Lo que no se puede medir (falta la cotizacion o no rige ningun umbral) queda pendiente, con su motivo, y se reintenta:
 * nunca se da por no alcanzado. **Reserva:** nada de esto emite un aviso ni responde a la persona.
 */
@Service
public class EvaluarOperacionUif {

    public enum Salida {
        EVALUADA,
        YA_ESTABA,
        SIN_TITULAR,
        PENDIENTE
    }

    private final Datos datos;
    private final OperacionEvaluadaRepositorio evaluadas;
    private final CotizacionDelDolarRepositorio cotizaciones;
    private final OperacionRelevanteRepositorio umbrales;
    private final CU41RegistrarPcc01 pcc;
    private final CU42RegistrarRog rog;
    private final Reloj reloj;

    public EvaluarOperacionUif(
            Datos datos,
            OperacionEvaluadaRepositorio evaluadas,
            CotizacionDelDolarRepositorio cotizaciones,
            OperacionRelevanteRepositorio umbrales,
            CU41RegistrarPcc01 pcc,
            CU42RegistrarRog rog,
            Reloj reloj) {
        this.datos = datos;
        this.evaluadas = evaluadas;
        this.cotizaciones = cotizaciones;
        this.umbrales = umbrales;
        this.pcc = pcc;
        this.rog = rog;
        this.reloj = reloj;
    }

    @Transactional
    public Salida evaluar(Operacion operacion, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> evaluar(dsl, operacion, ctx));
    }

    private Salida evaluar(DSLContext dsl, Operacion operacion, ContextoSesion ctx) {
        operacion.titularId().ifPresent(titular -> evaluadas.bloquearPersona(dsl, titular));
        Optional<String> anterior = evaluadas.estadoDe(dsl, operacion.transaccionId());
        if (anterior.filter(e -> !e.startsWith("PENDIENTE")).isPresent()) {
            return Salida.YA_ESTABA;
        }
        // El dia que cuenta es el de La Paz: es el que define la ventana y el mes que se remite.
        LocalDate fecha = operacion.ocurridaEn().atZoneSameInstant(Reloj.ZONA).toLocalDate();
        String concepto = ConceptoRog.de(operacion.tipo());

        if (operacion.titularId().isEmpty()) {
            guardar(dsl, operacion, concepto, fecha, OperacionEvaluadaRepositorio.SIN_TITULAR);
            return Salida.SIN_TITULAR;
        }
        List<Umbral> vigentes = umbrales.umbralesVigentes(dsl, concepto, fecha);
        if (vigentes.isEmpty()) {
            guardar(dsl, operacion, concepto, fecha, OperacionEvaluadaRepositorio.PENDIENTE_UMBRAL);
            return Salida.PENDIENTE;
        }
        Optional<EnDolares> medido = cotizaciones.convertir(dsl, operacion.monto(), operacion.moneda(), fecha);
        if (medido.isEmpty()) {
            guardar(dsl, operacion, concepto, fecha, OperacionEvaluadaRepositorio.PENDIENTE_TIPO_CAMBIO);
            return Salida.PENDIENTE;
        }
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        evaluadas.guardar(
                dsl,
                operacion,
                concepto,
                fecha,
                new Resultado(OperacionEvaluadaRepositorio.EVALUADA, medido.get(), ahora));

        var nueva = new Medida(
                operacion.transaccionId(),
                concepto,
                operacion.monto(),
                operacion.moneda(),
                medido.get(),
                fecha,
                operacion.ocurridaEn());
        for (boolean esPcc : new boolean[] {true, false}) {
            var propios = vigentes.stream()
                    .filter(u -> ConceptoRog.esRog(u.formulario()) != esPcc)
                    .toList();
            if (!propios.isEmpty()) {
                medir(dsl, propios, operacion.titularId().get(), nueva, new Registrador(esPcc, ctx));
            }
        }
        return Salida.EVALUADA;
    }

    private void guardar(DSLContext dsl, Operacion operacion, String concepto, LocalDate fecha, String estado) {
        evaluadas.guardar(dsl, operacion, concepto, fecha, new Resultado(estado, null, null));
    }

    /** Mide la operacion nueva y las posteriores a las que les cambia la ventana, y registra las que alcanzan. */
    private void medir(DSLContext dsl, List<Umbral> propios, UUID titular, Medida nueva, Registrador registrador) {
        Optional<Umbral> acumulado =
                propios.stream().filter(Umbral::esAcumulado).findFirst();
        if (acumulado.isEmpty()) {
            registrador.registrar(titular, nueva, BigDecimal.ZERO, nueva.fecha(), null);
            return;
        }
        Umbral u = acumulado.get();
        var reglas = new ReglasDelDia(dsl, u);
        if (reglas.quedaFueraDeLaSuma(nueva)) {
            // Alcanza sola el umbral individual: no suma en la ventana y no le cambia nada a las demas.
            registrador.registrar(titular, nueva, BigDecimal.ZERO, nueva.fecha(), null);
            return;
        }
        // Lo que puede cambiar son las ventanas que incluyen a la nueva; medirlas exige un tramo igual hacia atras.
        int otrosDias = u.ventanaDias() - 1;
        List<Medida> tramo = evaluadas
                .enVentana(
                        dsl,
                        titular,
                        evaluadas.conceptosDelInciso(dsl, u.formulario(), u.inciso()),
                        nueva.fecha().minusDays(otrosDias),
                        nueva.fecha().plusDays(otrosDias))
                .stream()
                .filter(m -> !reglas.quedaFueraDeLaSuma(m))
                .toList();
        Map<UUID, Medida> porId = tramo.stream().collect(Collectors.toMap(Medida::transaccionId, m -> m));
        var medidas = VentanaDeAcumulacion.medir(
                tramo.stream()
                        .map(m -> new VentanaDeAcumulacion.Operacion(m.transaccionId(), m.fecha(), m.montoUsd()))
                        .toList(),
                evaluadas.registradas(dsl, titular, u.formulario(), u.inciso()),
                u.ventanaDias(),
                o -> reglas.umbralAcumulado(porId.get(o.transaccionId())));

        boolean desdeLaNueva = false;
        UUID cierre = null;
        for (var medida : medidas) {
            UUID previo = medida.cierreAnterior().orElse(cierre);
            Medida operacion = porId.get(medida.operacion().transaccionId());
            desdeLaNueva = desdeLaNueva || operacion.transaccionId().equals(nueva.transaccionId());
            cierre = desdeLaNueva
                    ? registrador
                            .registrar(titular, operacion, medida.acumuladoPrevio(), medida.desde(), previo)
                            .orElse(previo)
                    : previo;
        }
    }

    /** CU-41 y CU-42 deciden si alcanza: aca solo llega medida. Devuelve el registro acumulado, si quedo uno. */
    private final class Registrador {

        private final boolean esPcc;
        private final ContextoSesion ctx;

        Registrador(boolean esPcc, ContextoSesion ctx) {
            this.esPcc = esPcc;
            this.ctx = ctx;
        }

        Optional<UUID> registrar(UUID titular, Medida m, BigDecimal previo, LocalDate desde, UUID cierreAnterior) {
            var entrada = new EntradaUmbral(
                    titular,
                    m.transaccionId(),
                    m.concepto(),
                    m.monto(),
                    m.moneda(),
                    m.enDolares(),
                    previo,
                    cierreAnterior,
                    desde,
                    m.fecha(),
                    m.ocurridaEn(),
                    false,
                    null,
                    null,
                    null);
            var registros = esPcc
                    ? pcc.registrar(entrada, ctx).registros()
                    : rog.registrar(entrada, ctx).registros();
            return registros.stream()
                    .filter(CU41RegistrarPcc01.Registro::esAcumulada)
                    .map(CU41RegistrarPcc01.Registro::registroId)
                    .findFirst();
        }
    }

    /** Los umbrales que regian el dia de cada operacion del tramo: puede haber cambiado la norma en el medio. */
    private final class ReglasDelDia {

        private final DSLContext dsl;
        private final Umbral guia;
        private final Map<String, List<Umbral>> porConceptoYDia = new HashMap<>();

        ReglasDelDia(DSLContext dsl, Umbral guia) {
            this.dsl = dsl;
            this.guia = guia;
        }

        private List<Umbral> de(Medida m) {
            return porConceptoYDia.computeIfAbsent(
                    m.concepto() + m.fecha(), k -> umbrales.umbralesVigentes(dsl, m.concepto(), m.fecha()));
        }

        Optional<BigDecimal> umbralAcumulado(Medida m) {
            return de(m).stream()
                    .filter(u -> u.esAcumulado()
                            && u.formulario().equals(guia.formulario())
                            && u.inciso().equals(guia.inciso()))
                    .map(Umbral::umbralUsd)
                    .findFirst();
        }

        /** Art. 53 I d: en los ROG acumulan solo las operaciones menores al umbral individual. */
        boolean quedaFueraDeLaSuma(Medida m) {
            return ConceptoRog.esRog(guia.formulario())
                    && de(m).stream()
                            .anyMatch(u -> !u.esAcumulado()
                                    && u.formulario().equals(guia.formulario())
                                    && m.montoUsd().compareTo(u.umbralUsd()) >= 0);
        }
    }
}
