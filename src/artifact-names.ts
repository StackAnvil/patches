// Older releases have no build ID. Keep their download links and bundles usable.
export const stackJarSuffix = /-StackAnvil(?:\.([a-zA-Z0-9][a-zA-Z0-9._-]*))?\.jar$/u;
export const modpackPattern = /^StackAnvil-(.+?)(?:-v[a-zA-Z0-9][a-zA-Z0-9._-]*)?\.mrpack$/u;

export const addonPattern = new RegExp(`^viafabricplus-bedrock-.+${stackJarSuffix.source}`, "u");
export const proxyPattern = new RegExp(`^ViaProxy-.+${stackJarSuffix.source}`, "u");

/** The ViaVersion adapter is the main CubeConverter JAR. These modules ship separately. */
export const cubeModuleNames = [
  "molang",
  "molang-modern",
  "image-io",
  "vv-pack-io",
  "vv-json-ui",
] as const;
