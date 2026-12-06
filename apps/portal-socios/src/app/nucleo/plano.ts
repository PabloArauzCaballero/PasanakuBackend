/**
 * Los clientes generados (`clientes/angular/*`) declaran los catálogos cerrados como `enum` de TypeScript. La vista
 * los compara con literales (`'PUBLICADA'`), así que cada tipo del contrato se consume «aplanado»: un `enum` de cadenas
 * pasa a la unión de sus literales y el resto del tipo queda igual. No cambia ningún dato: es solo la forma del tipo.
 */
export type Plano<T> = T extends string
  ? `${T}`
  : T extends readonly (infer U)[]
    ? Plano<U>[]
    : T extends object
      ? { [K in keyof T]: Plano<T[K]> }
      : T
