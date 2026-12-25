package bo.aportaya.nucleofinanciero.infraestructura;

/**
 * Donde puede existir un doble que simula dinero, y donde no. Una sola definicion para los dobles y sus guardias: si cada
 * uno escribiera la suya, un perfil combinado ({@code local,production}) podria encender uno y apagar la otra.
 */
final class PerfilDePrueba {

    static final String SI = "(local | test) & !production & !staging";
    static final String NO = "(!local & !test) | production | staging";

    private PerfilDePrueba() {}
}
