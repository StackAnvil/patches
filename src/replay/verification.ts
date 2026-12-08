import { Record as EffectRecord, Schema } from "effect";

/** Only the exact normal transfer notice is expected in a transfer-enabled live session. */
export function clientSessionFailed(log: string, allowTransfers = false): boolean {
  const observed = allowTransfers
    ? log.replaceAll(/^.*Client disconnected with reason: Transferred to another server\r?$/gmu, "")
    : log;
  return (
    /Client disconnected with reason:|Failed to handle packet|ReadTimeoutException|(?:Unreported|Reported) exception thrown!|A fatal error has been detected by the Java Runtime Environment|Mixin transformation .* failed|handlerAdded\(\) has thrown/u.test(
      observed,
    ) || /^.*\[Server Connector #\d+\/ERROR\]: Couldn't connect to server\r?$/mu.test(observed)
  );
}

/**
 * A native recorder session ends on a relay failure or a closed connection. With transfers, each
 * redirected transfer keeps the recorder open for the native client's next connection.
 */
export function nativeSessionEnded(log: string, allowTransfers = false): boolean {
  if (/Native connection failed:|Native capture failed:/u.test(log)) return true;
  const closed = log.match(/StackAnvil native capture connection closed/gu)?.length ?? 0;
  const redirected = allowTransfers
    ? (log.match(/Native transfer redirected through the recorder/gu)?.length ?? 0)
    : 0;
  return closed > redirected;
}

export interface SceneFeatures {
  skinUpdates: number;
  geometrySkinUpdates: number;
  localGeometrySkinUpdates: number;
  skinTextures: string[];
  fullSkinRecords: Record<string, number>;
  customActorIdentifiers: string[];
  unregisteredActorIdentifiers?: string[];
}

export interface RenderAudit {
  installedSkins: number;
  installedGeometrySkins: number;
  rejectedSkins: number;
  nativePlayerRendererSelections: number;
  nativePlayerRenderFrames: number;
  nativeOtherPlayerRenderFrames: number;
  thirdPersonScene: boolean;
  actorIdentifiers: string[];
  evaluatedModels: string[];
  nativeCustomActorResolvedModels: number;
  nativeCustomActorRenderFrames: number;
  skinTextures: string[];
  fullSkinRecords: Record<string, number>;
}

interface ControllerAudit {
  schema: number;
  transformed: boolean;
  identifiers: Record<string, number>;
  failures: string[];
}

const Strings = Schema.String.pipe(Schema.Array, Schema.mutable);
const Counts = Schema.Record(Schema.String, Schema.Finite);

export const SceneFeaturesSchema = Schema.Struct({
  skinUpdates: Schema.Finite,
  geometrySkinUpdates: Schema.Finite,
  localGeometrySkinUpdates: Schema.Finite,
  skinTextures: Strings,
  fullSkinRecords: Counts,
  customActorIdentifiers: Strings,
  unregisteredActorIdentifiers: Schema.optionalKey(Strings),
});

/** A malformed audit counts as missing, so verification reports it instead of crashing. */
export const isRenderAudit = Schema.is(
  Schema.Struct({
    installedSkins: Schema.Finite,
    installedGeometrySkins: Schema.Finite,
    rejectedSkins: Schema.Finite,
    nativePlayerRendererSelections: Schema.Finite,
    nativePlayerRenderFrames: Schema.Finite,
    nativeOtherPlayerRenderFrames: Schema.Finite,
    thirdPersonScene: Schema.Boolean,
    actorIdentifiers: Strings,
    evaluatedModels: Strings,
    nativeCustomActorResolvedModels: Schema.Finite,
    nativeCustomActorRenderFrames: Schema.Finite,
    skinTextures: Strings,
    fullSkinRecords: Counts,
  }),
);

export const isControllerAudit = Schema.is(
  Schema.Struct({
    schema: Schema.Finite,
    transformed: Schema.Boolean,
    identifiers: Counts,
    failures: Strings,
  }),
);

export interface ControllerObservation {
  required: boolean;
  audit?: ControllerAudit | undefined;
}

/** Compare packet expectations with client drawing and controller evaluation on the active route. */
export function verifyRendering(
  expected: SceneFeatures,
  actual: RenderAudit | undefined,
  clientLog: string,
  hasOtherPlayers: boolean,
  controller?: ControllerObservation,
): string[] {
  const failures: string[] = [];
  const unregistered = new Set(expected.unregisteredActorIdentifiers);
  let proxyActors: string[] = [];
  if (controller?.required) {
    const audit = controller.audit;
    if (
      audit?.schema !== 1 ||
      typeof audit.transformed !== "boolean" ||
      (expected.customActorIdentifiers.length > 0 && !audit.transformed) ||
      !Array.isArray(audit.failures) ||
      audit.failures.length > 0 ||
      typeof audit.identifiers !== "object" ||
      Array.isArray(audit.identifiers) ||
      EffectRecord.values(audit.identifiers).some(
        (count) => !Number.isSafeInteger(count) || count <= 0,
      )
    ) {
      failures.push("The proxy produced no valid controller evaluation audit.");
    } else proxyActors = EffectRecord.keys(audit.identifiers);
  }

  if (expected.skinUpdates || expected.customActorIdentifiers.length > 0) {
    if (!actual) return [...failures, "The native renderer produced no audit."];
    if (actual.installedSkins !== expected.skinUpdates || actual.rejectedSkins)
      failures.push("The client did not install every recorded skin update.");
    if (actual.installedGeometrySkins !== expected.geometrySkinUpdates)
      failures.push("The client did not install every recorded skin geometry.");
    const installed = new Set(actual.skinTextures);
    if (
      expected.skinTextures.some((texture) => !installed.has(texture)) ||
      installed.size !== expected.skinTextures.length
    )
      failures.push("Installed skin dimensions or pixels differ from the recording.");
    const records = actual.fullSkinRecords;
    if (
      EffectRecord.toEntries(expected.fullSkinRecords).some(
        ([hash, count]) => records[hash] !== count,
      ) ||
      EffectRecord.keys(records).length !== EffectRecord.keys(expected.fullSkinRecords).length
    )
      failures.push("Installed skin records differ from the recording.");
    if (hasOtherPlayers && !actual.nativePlayerRendererSelections)
      failures.push("The client did not select the native player renderer.");
    if (
      expected.localGeometrySkinUpdates &&
      (!actual.thirdPersonScene || !actual.nativePlayerRenderFrames)
    )
      failures.push(
        "The client did not render the recorded local avatar in the third-person scene.",
      );
    if (
      hasOtherPlayers &&
      expected.geometrySkinUpdates > expected.localGeometrySkinUpdates &&
      !actual.nativeOtherPlayerRenderFrames
    )
      failures.push(
        "The client did not submit recorded remote-player geometry to the native renderer.",
      );
    const evaluated = controller?.required ? proxyActors : actual.actorIdentifiers;
    const actors = new Set(evaluated);
    if (controller?.required && evaluated.some((identifier) => unregistered.has(identifier)))
      failures.push("An unregistered actor reached proxy controller evaluation.");
    if (actual.actorIdentifiers.some((identifier) => unregistered.has(identifier)))
      failures.push("An unregistered actor unexpectedly reached custom model evaluation.");
    if (expected.customActorIdentifiers.some((identifier) => !actors.has(identifier)))
      failures.push("Some recorded custom actors never reached native model evaluation.");
    if (expected.customActorIdentifiers.length > 0) {
      if (actual.evaluatedModels.length === 0)
        failures.push("The client evaluated no custom actor models.");
      if (
        !(actual.nativeCustomActorResolvedModels > 0) ||
        !(actual.nativeCustomActorRenderFrames > 0)
      )
        failures.push(
          "The native custom actor renderer did not resolve and submit drawable models.",
        );
    }
  }
  if (
    /Couldn't parse item model|Failed to load model|Unable to bake model|Failed to bake|Multiple atlases|Failed to evaluate render controller|Failed to initialize custom entity variables|Could not evaluate the server's player render controllers|Could not load the server's player animation graph|Could not load native actor graph|Could not load classic skin animations|Failed to parse Bedrock (?:player geometry|persona geometry|skin options)/u.test(
      clientLog,
    )
  )
    failures.push("The replay reported model parsing, baking, or controller failures.");
  if (
    /Missing textures in model|Missing texture references in model|Missing bedrock -> java block state mapping|Missing bedrock entity type|Unresolved server player costume|Unresolved native entity (?:geometry|texture)|Selected unresolved custom entity model|Selected unresolved custom item icon/u.test(
      clientLog,
    )
  )
    failures.push("The scene has unresolved block, entity, or texture mappings.");
  if (
    [...clientLog.matchAll(/Unknown bedrock entity type: ([^\s]+)/gu)].some(
      ([, type]) => type === undefined || !unregistered.has(type),
    )
  )
    failures.push("The client rejected an advertised actor type.");
  if (
    /Client disconnected with reason|Failed to handle packet|ReadTimeoutException|(?:Unreported|Reported) exception thrown!|A fatal error has been detected by the Java Runtime Environment|Mixin transformation .* failed|handlerAdded\(\) has thrown/u.test(
      clientLog,
    )
  )
    failures.push("The replay client disconnected or failed to handle a packet.");
  return failures;
}
