package bo.aportaya.auditoria.dominio;

/** Un indicador vigente del catalogo, para elegirlo al armar un tablero (CU-240). */
public record IndicadorDisponible(String codigo, String familia, String duenoFamilia, String formula) {}
