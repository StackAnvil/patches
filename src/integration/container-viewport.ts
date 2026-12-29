export interface ContainerWindow {
  width: number;
  height: number;
  containerScale?: number;
  offsetX?: number;
}

// Native desktop UI uses a 376 x 250 minimum viewport independently of Java's GUI scale.
export function nativeContainerScale(window: ContainerWindow): number {
  return Math.max(1, Math.min(8, Math.floor(window.width / 376), Math.floor(window.height / 250)));
}

export function containerPoint(
  window: ContainerWindow,
  imageWidth: number,
  imageHeight: number,
  x: number,
  y: number,
): readonly [number, number] {
  const scale = window.containerScale ?? 2;
  // Capture floors ratios against the last pixel index. Address the pixel center.
  return [
    ((window.width - imageWidth * scale) / 2 + (x + (window.offsetX ?? 0)) * scale + 0.5) /
      (window.width - 1),
    ((window.height - imageHeight * scale) / 2 + y * scale + 0.5) / (window.height - 1),
  ];
}

// Sparse panels can be solid gray at every sample inside the smaller candidate.
export function containerScales(window: ContainerWindow): Set<number> {
  const scale = nativeContainerScale(window);
  return new Set([Math.max(scale, 2), Math.min(scale, 2)]);
}

export async function chestViewport(
  window: ContainerWindow,
  readPixel: (x: number, y: number) => Promise<number[]>,
): Promise<ContainerWindow | null> {
  for (const containerScale of containerScales(window)) {
    const candidate = { ...window, containerScale };
    const pixels = await Promise.all(
      (
        [
          [10, 15],
          [82, 15],
          [10, 162],
          [150, 162],
        ] as const
      ).map(([x, y]) => readPixel(...containerPoint(candidate, 176, 168, x, y))),
    );
    if (
      pixels.every(
        (pixel) => pixel.length === 3 && pixel.every((channel) => Math.abs(channel - 198) <= 2),
      )
    ) {
      return candidate;
    }
  }
  return null;
}

// Java's survival inventory and a single chest share the lower slots. Only the inventory has the shield slot.
export async function javaInventoryViewport(
  window: ContainerWindow,
  readPixel: (x: number, y: number) => Promise<number[]>,
): Promise<ContainerWindow | null> {
  const samples = [
    [76, 61, 55],
    [7, 83, 55],
    [7, 141, 55],
    [6, 82, 198],
  ] as const;
  // Java moves the panel 77 GUI units right when the recipe book fits beside it.
  for (const offsetX of [0, 77]) {
    const panel = { ...window, offsetX };
    if ((176 + 2 * offsetX) * (window.containerScale ?? 2) > window.width) continue;
    const matches = await Promise.all(
      samples.map(async ([x, y, shade]) => {
        const pixel = await readPixel(...containerPoint(panel, 176, 166, x, y));
        return pixel.length === 3 && pixel.every((channel) => Math.abs(channel - shade) <= 2);
      }),
    );
    if (matches.every(Boolean)) return panel;
  }
  return null;
}
