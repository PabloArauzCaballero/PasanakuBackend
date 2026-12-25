package bo.aportaya.plataforma.mensajeria;

import java.util.Map;

/**
 * El minimo de personas de cada indicador de este servicio ({@code aportaya.indicadores.minimos}), para decir que partes de un
 * periodo no llegan. El catalogo es de {@code auditoria} y es quien decide: si aca hubiera otro numero, retendria de mas y
 * nunca de menos. {@code MinimosDeIndicadoresTest} compara los dos.
 */
public record MinimosDeIndicadores(Map<String, Integer> porCodigo) {

    public MinimosDeIndicadores {
        porCodigo = Map.copyOf(porCodigo);
    }

    /** Se pide al armar el calculador: si falta, el servicio no arranca. */
    public int de(String codigo) {
        Integer minimo = porCodigo.get(codigo);
        if (minimo == null) {
            throw new IllegalStateException("Falta aportaya.indicadores.minimos para " + codigo + ".");
        }
        return minimo;
    }
}
