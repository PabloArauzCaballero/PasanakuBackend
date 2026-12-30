package bo.aportaya.publicidad.aplicacion;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Indicador;
import bo.aportaya.plataforma.dominio.Indicador.Definicion;
import bo.aportaya.plataforma.dominio.Indicador.Medicion;
import bo.aportaya.plataforma.dominio.Indicador.Motivo;
import bo.aportaya.plataforma.dominio.Indicador.Unidad;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import bo.aportaya.plataforma.mensajeria.CalculadorDeIndicadores;
import bo.aportaya.publicidad.infraestructura.IndicadoresDePublicidadRepositorio;
import java.util.ArrayList;
import java.util.List;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * Tableros · MARKETING de {@code publicidad}: vistas, toques, tasa, conversiones, clics en enlaces y
 * presupuesto usado. Los registros son
 * append-only y fechados, asi que cualquier periodo se puede volver a calcular.
 */
@Component
public class IndicadoresDeAnuncios implements CalculadorDeIndicadores {

    private final IndicadoresDePublicidadRepositorio repositorio;

    public IndicadoresDeAnuncios(IndicadoresDePublicidadRepositorio repositorio) {
        this.repositorio = repositorio;
    }

    @Override
    public List<Calculado> calcular(DSLContext dsl, PeriodoDeTablero periodo) {
        var rango = periodo.rango();
        long vistas = repositorio.vistas(dsl, rango);
        long toques = repositorio.toques(dsl, rango);
        var calculados = new ArrayList<Calculado>();
        calculados.add(conteo("ANUNCIOS_MOSTRADOS", "Anuncios mostrados", vistas));
        calculados.add(conteo("CLICS_EN_ANUNCIOS", "Clics en anuncios", toques));
        var tasa = new Definicion("TASA_DE_CLICS", Unidad.PORCENTAJE, 0, false);
        calculados.add(
                Calculado.reconstruible(Indicador.publicar(tasa, Medicion.tasa(toques, vistas), null), "Tasa de clics")
                        .con(repositorio.delaTasa(dsl, rango)));
        calculados.add(conversiones(dsl, periodo));
        calculados.add(conteo("CLICS_EN_ENLACES", "Clics en enlaces", repositorio.clicsEnEnlaces(dsl, rango)));
        var presupuesto = new Definicion("PRESUPUESTO_CONSUMIDO", Unidad.DINERO, 0, false);
        for (Moneda moneda : Moneda.values()) {
            var gasto = repositorio.consumido(dsl, rango, moneda.name());
            var indicador = Indicador.publicar(
                    presupuesto, Medicion.de(Dinero.de(gasto.total(), moneda), gasto.cargos()), null);
            calculados.add(Calculado.reconstruible(indicador, "Presupuesto consumido")
                    .con(repositorio.anunciantes(dsl, rango, moneda.name())));
        }
        return List.copyOf(calculados);
    }

    /** Mientras nada registre conversiones no hay «0 conversiones»: la fuente no esta configurada. */
    private Calculado conversiones(DSLContext dsl, PeriodoDeTablero periodo) {
        var definicion = new Definicion("CONVERSIONES", Unidad.CONTEO, 0, false);
        var indicador = repositorio.hayRegistroDeConversiones(dsl)
                ? Indicador.publicar(definicion, Medicion.conteo(repositorio.conversiones(dsl, periodo.rango())), null)
                : Indicador.sinValor(definicion, Motivo.FUENTE_NO_CONFIGURADA);
        return Calculado.reconstruible(indicador, "Conversiones");
    }

    private static Calculado conteo(String codigo, String nombre, long cuantos) {
        return Calculado.reconstruible(
                Indicador.publicar(new Definicion(codigo, Unidad.CONTEO, 0, false), Medicion.conteo(cuantos), null),
                nombre);
    }
}
