import { nativeWaylandEnvironment } from "../lab/wayland.ts";

/** Keep one display binding for the entire UI command, including window selection. */
export function captureUiEnvironment(
  ownedDisplay: () => Promise<NodeJS.ProcessEnv | undefined>,
  desktopEnvironment: NodeJS.ProcessEnv,
): () => Promise<NodeJS.ProcessEnv> {
  let environment: Promise<NodeJS.ProcessEnv> | undefined;
  return () =>
    (environment ??= (async () => {
      const isolated = await ownedDisplay();
      if (isolated) return nativeWaylandEnvironment(isolated);
      if (desktopEnvironment["STACKANVIL_USE_DESKTOP"] === "1")
        return nativeWaylandEnvironment(desktopEnvironment);
      throw new Error(
        "The private display is stopped. Start the lab display before using capture UI. Desktop capture requires explicit STACKANVIL_USE_DESKTOP=1.",
      );
    })());
}
