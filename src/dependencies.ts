import { getTargets, type Target } from "./model.ts";
import { Record as EffectRecord } from "effect";

export function buildOrder(targets: Record<string, Target>, requested: string): string[] {
  if (requested !== "all" && requested !== "cubeconverter" && !targets[requested])
    throw new Error(`Unknown target ${requested}`);
  const permanent = new Set<string>();
  const visiting = new Set<string>();
  const ordered: string[] = [];

  function visit(id: string): void {
    if (permanent.has(id)) return;
    if (visiting.has(id)) throw new Error(`Dependency cycle includes ${id}`);
    const target = id === "cubeconverter" ? { dependsOn: [] } : targets[id];
    if (!target) throw new Error(`Unknown dependency ${id}`);
    visiting.add(id);
    for (const dependency of target.dependsOn) visit(dependency);
    visiting.delete(id);
    permanent.add(id);
    ordered.push(id);
  }

  for (const id of requested === "all" ? EffectRecord.keys(targets) : [requested]) visit(id);
  return ordered;
}

/** The Fabric artifact uses the same pinned checkout as the core it embeds. */
export function buildTargets(stacks: Record<string, Target>): Record<string, Target> {
  const targets: Record<string, Target> = {};
  Object.setPrototypeOf(targets, null);
  for (const [id, stack] of EffectRecord.toEntries(stacks)) {
    targets[id] = stack;
    if (stack.fabric) {
      const { fabric, ...core } = stack;
      targets["viafabricplus-bedrock"] = { ...core, ...fabric, dependsOn: [id] };
    }
  }
  return targets;
}

export async function releaseProjects() {
  return buildOrder(buildTargets(await getTargets()), "all");
}
