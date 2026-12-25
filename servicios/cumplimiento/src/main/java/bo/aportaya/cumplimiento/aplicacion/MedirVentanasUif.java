package bo.aportaya.cumplimiento.aplicacion;

import bo.aportaya.cumplimiento.aplicacion.CU41RegistrarPcc01.EntradaUmbral;
import bo.aportaya.cumplimiento.dominio.ConceptoRog;
import bo.aportaya.cumplimiento.dominio.VentanaDeAcumulacion;
import bo.aportaya.cumplimiento.infraestructura.MedicionCorregidaRepositorio;
import bo.aportaya.cumplimiento.infraestructura.OperacionEvaluadaRepositorio;
import bo.aportaya.cumplimiento.infraestructura.OperacionEvaluadaRepositorio.Medida;
import bo.aportaya.cumplimiento.infraestructura.OperacionEvaluadaRepositorio.RegistroPrevio;
import bo.aportaya.cumplimiento.infraestructura.OperacionRelevanteRepositorio;
import bo.aportaya.cumplimiento.infraestructura.OperacionRelevanteRepositorio.Umbral;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * Que ventanas cambian cuando una persona tiene una medida nueva o corregida, y que formularios nacen de eso. Quien llama ya tomo
 * a la persona ({@code bloquearPersona}) y ya guardo la medida.
 *
 * <p>Un formulario existente nunca se toca ni se repite. El que toca una correccion se mide de nuevo y el resultado se guarda
 * aparte (R-UIF-23): si ya no alcanza, deja de cerrar la ventana y la cuenta sigue de largo.
 */
@Component
public class MedirVentanasUif {

    private final OperacionEvaluadaRepositorio evaluadas;
    private final OperacionRelevanteRepositorio umbrales;
    private final MedicionCorregidaRepositorio correcciones;
    private final CU41RegistrarPcc01 pcc;
    private final CU42RegistrarRog rog;

    public MedirVentanasUif(
            OperacionEvaluadaRepositorio evaluadas,
            OperacionRelevanteRepositorio umbrales,
            MedicionCorregidaRepositorio correcciones,
            CU41RegistrarPcc01 pcc,
            CU42RegistrarRog rog) {
        this.evaluadas = evaluadas;
        this.umbrales = umbrales;
        this.correcciones = correcciones;
        this.pcc = pcc;
        this.rog = rog;
    }

    /** Una operacion recien medida: ella y las posteriores a las que les cambia la ventana. */
    void alEntrar(DSLContext dsl, UUID titular, Medida nueva, ContextoSesion ctx) {
        medir(dsl, titular, List.of(nueva), false, ctx);
    }

    /** Las corregidas de una persona, en el orden del libro y ya con su medida nueva. */
    void alCorregir(DSLContext dsl, UUID titular, List<Medida> corregidas, ContextoSesion ctx) {
        correcciones.medirDeNuevoLosIndividuales(
                dsl, corregidas.stream().map(Medida::transaccionId).toList());
        medir(dsl, titular, corregidas, true, ctx);
    }

    private void medir(DSLContext dsl, UUID titular, List<Medida> nuevas, boolean corrige, ContextoSesion ctx) {
        for (boolean esPcc : new boolean[] {true, false}) {
            // Suman juntas las del mismo formulario e inciso; sin umbral acumulado, cada una se mide sola.
            Map<String, Umbral> acumulados = new LinkedHashMap<>();
            Map<String, List<Medida>> porInciso = new LinkedHashMap<>();
            var registrador = new Registrador(esPcc, ctx);
            for (Medida m : nuevas) {
                var propios = umbrales.umbralesVigentes(dsl, m.concepto(), m.fecha()).stream()
                        .filter(u -> ConceptoRog.esRog(u.formulario()) != esPcc)
                        .toList();
                var acumulado = propios.stream().filter(Umbral::esAcumulado).findFirst();
                if (acumulado.isPresent()) {
                    String clave =
                            acumulado.get().formulario() + acumulado.get().inciso();
                    acumulados.putIfAbsent(clave, acumulado.get());
                    porInciso.computeIfAbsent(clave, k -> new ArrayList<>()).add(m);
                } else if (!propios.isEmpty()) {
                    registrador.registrar(titular, m, BigDecimal.ZERO, m.fecha(), null);
                }
            }
            acumulados.forEach((clave, u) -> medirVentana(dsl, titular, u, porInciso.get(clave), corrige, registrador));
        }
    }

    private void medirVentana(
            DSLContext dsl, UUID titular, Umbral u, List<Medida> nuevas, boolean corrige, Registrador registrador) {
        var reglas = new ReglasDelDia(dsl, u);
        // Las que alcanzan solas el umbral individual no suman en la ventana.
        var solas = nuevas.stream().filter(reglas::quedaFueraDeLaSuma).toList();
        solas.forEach(m -> registrador.registrar(titular, m, BigDecimal.ZERO, m.fecha(), null));
        if (!corrige && !solas.isEmpty()) {
            return; // Una nueva que no suma no les cambia nada a las demas. Una corregida si: antes podia sumar.
        }
        Medida primera = nuevas.getFirst();
        // Lo que puede cambiar son las ventanas que las incluyen; medirlas exige un tramo igual hacia atras. Si un
        // registro deja de
        // cerrar la suya, ademas se alargan las que le siguen: otro tramo hacia adelante.
        int otrosDias = u.ventanaDias() - 1;
        List<Medida> tramo = evaluadas
                .enVentana(
                        dsl,
                        titular,
                        evaluadas.conceptosDelInciso(dsl, u.formulario(), u.inciso()),
                        primera.fecha().minusDays(otrosDias),
                        nuevas.getLast().fecha().plusDays((corrige ? 2L : 1L) * otrosDias))
                .stream()
                .filter(m -> !reglas.quedaFueraDeLaSuma(m))
                .toList();
        Map<UUID, Medida> porId = tramo.stream().collect(Collectors.toMap(Medida::transaccionId, Function.identity()));

        Map<UUID, UUID> cierran = new HashMap<>();
        Map<UUID, RegistroPrevio> enDuda = new LinkedHashMap<>();
        for (var registro : evaluadas.registradas(dsl, titular, u.formulario(), u.inciso())) {
            if (registro.alcanza() && !(corrige && loToca(registro, nuevas))) {
                cierran.put(registro.transaccionId(), registro.id());
            } else {
                enDuda.put(registro.transaccionId(), registro);
            }
        }

        boolean desdeLaPrimera = false;
        UUID cierre = null;
        for (var medida : VentanaDeAcumulacion.medir(
                tramo.stream()
                        .map(m -> new VentanaDeAcumulacion.Operacion(m.transaccionId(), m.fecha(), m.montoUsd()))
                        .toList(),
                cierran,
                u.ventanaDias(),
                o -> reglas.umbralAcumulado(porId.get(o.transaccionId())))) {
            UUID previo = medida.cierreAnterior().orElse(cierre);
            Medida operacion = porId.get(medida.operacion().transaccionId());
            desdeLaPrimera = desdeLaPrimera || !operacion.ocurridaEn().isBefore(primera.ocurridaEn());
            if (!desdeLaPrimera) {
                cierre = previo;
                continue;
            }
            var registrado =
                    registrador.registrar(titular, operacion, medida.acumuladoPrevio(), medida.desde(), previo);
            var dudoso = enDuda.remove(operacion.transaccionId());
            if (dudoso != null) {
                BigDecimal total = medida.acumuladoPrevio().add(operacion.montoUsd());
                guardarSiCambio(dsl, dudoso, medida.desde(), total, registrado.isPresent());
            }
            cierre = registrado.orElse(previo);
        }
        // Las corregidas que ahora alcanzan solas ya no suman: su registro acumulado, si tenian, tampoco cierra nada.
        for (Medida m : solas) {
            var dudoso = enDuda.get(m.transaccionId());
            if (dudoso != null) {
                guardarSiCambio(dsl, dudoso, m.fecha(), m.montoUsd(), false);
            }
        }
    }

    /** Si alguna de las corregidas estaba en la ventana con que se hizo ese registro. */
    private static boolean loToca(RegistroPrevio registro, List<Medida> corregidas) {
        return corregidas.stream()
                .anyMatch(m -> !m.ocurridaEn().isAfter(registro.ocurridaEn())
                        && !m.fecha().isBefore(registro.ventanaDesde()));
    }

    private void guardarSiCambio(
            DSLContext dsl, RegistroPrevio registro, LocalDate desde, BigDecimal usd, boolean alcanza) {
        if (registro.alcanza() != alcanza || registro.medido().compareTo(usd) != 0) {
            correcciones.medirDeNuevo(dsl, registro.id(), desde, usd, alcanza);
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
