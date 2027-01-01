declare module 'csso' {
  export interface CssoMinifyResult {
    css: string
  }

  export function minify(source: string, options?: { restructure?: boolean }): CssoMinifyResult
}
