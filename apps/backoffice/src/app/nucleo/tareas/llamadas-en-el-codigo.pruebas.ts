import ts from 'typescript'

/** `GET /erp/ejercicios/{ejercicioId}/periodos`, como la publica el contrato. */
export type Llamada = string
/** Lo que publica el contrato para una ruta escrita en el código; varias si un segmento variable elige entre dos. */
export type Contrato = { rutas(escrita: string): readonly { ruta: string; verbos: readonly string[] }[]; delCliente(operationId: string): Llamada | undefined }

const VERBOS = new Set(['get', 'post', 'put', 'patch', 'delete'])

export function recorrer(nodo: ts.Node, ver: (n: ts.Node) => void): void {
  ver(nodo)
  ts.forEachChild(nodo, (h) => recorrer(h, ver))
}

/**
 * Las rutas del servidor escritas en una declaración, con su verbo. `http.post(url)` lo dice; una ruta que se arma para
 * otra función (`cargadorPorCursor(…, url)`, `post('/ruta')`) toma el del contrato: el único que haya, o la lectura.
 */
export function llamadasEn(nodo: ts.Node, contrato: Contrato): Set<Llamada> {
  const fuente = nodo.getSourceFile()
  const salida = new Set<Llamada>()
  if (/import \{[^}]*Service[^}]*\} from 'clientes\/angular\//.test(fuente.text)) {
    recorrer(nodo, (n) => {
      const l = ts.isPropertyAccessExpression(n) && contrato.delCliente(n.name.text)
      if (l) salida.add(l)
    })
  }
  if (!/gateway|lotesPorCursor/i.test(fuente.text)) return salida
  const constantes = new Map<string, ts.Expression>()
  const anotar = (n: ts.Node) => (ts.isVariableDeclaration(n) || ts.isPropertyDeclaration(n)) && ts.isIdentifier(n.name) && n.initializer && constantes.set(n.name.text, n.initializer)
  /** `private get base() { return `${this.gateway}/x` }`: lo que devuelve. */
  const anotarGetter = (n: ts.Node) => {
    const devuelve = ts.isGetAccessorDeclaration(n) ? n.body?.statements.find(ts.isReturnStatement)?.expression : undefined
    if (devuelve) constantes.set((n as ts.GetAccessorDeclaration).name.getText(), devuelve)
  }
  for (const s of fuente.statements) if (ts.isVariableStatement(s)) s.declarationList.declarations.forEach(anotar)
  recorrer(nodo, (n) => {
    anotar(n)
    anotarGetter(n)
  })
  const vistas = new Set<ts.Node>()
  const reenvia = /\.(post|put|patch|delete)(<[^(]*>)?\(`\$\{gateway\}\$\{\w+\}`/.exec(fuente.text)?.[1]?.toUpperCase()
  const pedir = (url: ts.Node | undefined, verbo: string) => {
    const nombre = url && (ts.isIdentifier(url) ? url.text : ts.isPropertyAccessExpression(url) && url.expression.kind === ts.SyntaxKind.ThisKeyword ? url.name.text : undefined)
    const real = nombre ? constantes.get(nombre) : url
    if (!real) return
    recorrer(real, (n) => {
      vistas.add(n)
      for (const r of contrato.rutas(rutaDe(n, constantes) ?? '')) salida.add(`${verbo} ${r.ruta}`)
      if (!contrato.rutas(rutaDe(n, constantes) ?? '').length && rutaDe(n, constantes)) salida.add(`${verbo} ${rutaDe(n, constantes)}`)
    })
  }
  recorrer(nodo, (n) => {
    if (ts.isCallExpression(n) && ts.isPropertyAccessExpression(n.expression) && VERBOS.has(n.expression.name.text) && /http/i.test(n.expression.expression.getText())) {
      pedir(n.arguments[0], n.expression.name.text.toUpperCase())
    }
    const metodo = ts.isObjectLiteralExpression(n) ? n.properties.find((x) => x.name?.getText() === 'method') : undefined
    if (metodo) pedir(n, /'([A-Z]+)'/.exec(metodo.getText())?.[1] ?? 'GET')
  })
  recorrer(nodo, (n) => {
    const ruta = vistas.has(n) || ((ts.isVariableDeclaration(n.parent) || ts.isPropertyDeclaration(n.parent)) && n.parent.name.getText() === 'base') ? undefined : rutaDe(n, constantes)
    if (!ruta) return
    for (const { ruta: publicada, verbos } of contrato.rutas(ruta)) {
      const posibles = verbos.length === 1 ? verbos : verbos.filter((v) => v === 'GET' || v === reenvia)
      for (const v of posibles) salida.add(`${v} ${publicada}`)
    }
  })
  return salida
}

/** La ruta de un texto que empieza en `/`, en el gateway o en otra constante o función del archivo que ya empieza ahí. */
function rutaDe(t: ts.Node, constantes: ReadonlyMap<string, ts.Expression>): string | undefined {
  if (ts.isStringLiteralLike(t)) return /^\/[a-z]/.test(t.text) ? t.text.split('?')[0]! : undefined
  if (!ts.isTemplateExpression(t)) return undefined
  const primera = t.templateSpans[0]!.expression.getText().replace(/^this\./, '')
  const base = constantes.get(primera.replace(/\(.*\)$/, ''))
  const deBase = base && ts.isArrowFunction(base) ? base.body : base
  let prefijo: string | undefined
  if (t.head.text.startsWith('/')) prefijo = `${t.head.text}{x}`
  else if (t.head.text === '' && deBase && ts.isTemplateExpression(deBase)) prefijo = rutaDe(deBase, constantes)
  else if (t.head.text === '' && /gateway/i.test(primera)) prefijo = ''
  if (prefijo === undefined) return undefined
  const ruta = (prefijo + t.templateSpans.map((s, i) => (i === 0 ? '' : '{x}') + s.literal.text).join('')).split('?')[0]!
  return /^\/[a-z]/.test(ruta) ? ruta : undefined
}
