import type { Setup } from "../lib/releases";
import { setupGuides } from "../lib/setups";
import { bedrockVersion } from "../lib/site";

/** Faces of an isometric box whose top face is centered on (x, y). */
function box(x: number, y: number, half: number, height: number) {
  const q = half / 2;
  return {
    top: `${x},${y - q} ${x + half},${y} ${x},${y + q} ${x - half},${y}`,
    left: `${x - half},${y} ${x},${y + q} ${x},${y + q + height} ${x - half},${y + height}`,
    right: `${x},${y + q} ${x + half},${y} ${x + half},${y + height} ${x},${y + q + height}`,
  };
}

function Box({
  x,
  y,
  half,
  height,
  tone,
}: {
  x: number;
  y: number;
  half: number;
  height: number;
  tone: "java" | "bedrock" | "steel" | "copper" | "graphite";
}) {
  const faces = box(x, y, half, height);
  return (
    <g className={`iso ${tone}`}>
      <polygon className="face-left" points={faces.left} />
      <polygon className="face-right" points={faces.right} />
      <polygon className="face-top" points={faces.top} />
    </g>
  );
}

/** A point on the visible left face of an isometric box. */
function leftPoint(x: number, y: number, half: number, height: number, a: number, b: number) {
  const q = half / 2;
  return [x - half + a * half, y + a * q + b * height] as const;
}

/** A point on the visible right face of an isometric box. */
function rightPoint(x: number, y: number, half: number, height: number, a: number, b: number) {
  const q = half / 2;
  return [x + a * half, y + q - a * q + b * height] as const;
}

function faceRect(
  point: (a: number, b: number) => readonly [number, number],
  a0: number,
  b0: number,
  a1: number,
  b1: number,
) {
  return [point(a0, b0), point(a1, b0), point(a1, b1), point(a0, b1)]
    .map(([x, y]) => `${x.toFixed(1)},${y.toFixed(1)}`)
    .join(" ");
}

const CLIENT = 150;
const ANVIL = 490;
const SERVER = 830;
const LANE_OUT = 322;
const LANE_IN = 336;

interface Lane {
  from: number;
  to: number;
  y: number;
  tone: "java" | "bedrock";
}

/** Java packets are cubes and Bedrock packets are flat tiles, so the lanes differ without color. */
const packetShape = { java: { half: 8, height: 9 }, bedrock: { half: 11, height: 4 } } as const;

function Packets({ lane }: { lane: Lane }) {
  const { half, height } = packetShape[lane.tone];
  return (
    <g>
      <line
        className={`lane-track ${lane.tone}`}
        x1={lane.from}
        x2={lane.to}
        y1={lane.y}
        y2={lane.y}
      />
      {[0, 1, 2].map((index) => (
        <g
          key={index}
          className="packet"
          style={{
            "--from": `${lane.from}px`,
            "--to": `${lane.to}px`,
            "--rest": `${lane.from + ((lane.to - lane.from) * (index + 0.5)) / 3}px`,
            "--index": index,
          }}
        >
          <Box x={0} y={lane.y} half={half} height={height} tone={lane.tone} />
        </g>
      ))}
    </g>
  );
}

function LaneCaption({ x, tone }: { x: number; tone: "java" | "bedrock" }) {
  return (
    <text className={`lane-caption ${tone}`} x={x} y={LANE_OUT - 16} textAnchor="middle">
      {tone === "java" ? "Java packets" : "Bedrock packets"}
    </text>
  );
}

/** The edge of the player's game. The Fabric setups move the translator inside it. */
function GameBoundary({ docked }: { docked: boolean }) {
  const left = CLIENT - 92;
  const top = 100;
  const bottom = 352;
  return (
    <g className="game-boundary" data-docked={docked}>
      <rect
        className="boundary proxy-boundary"
        x={left}
        y={top}
        width={CLIENT + 104 - left}
        height={bottom - top}
        rx="22"
      />
      <rect
        className="boundary docked-boundary"
        x={left}
        y={top}
        width={ANVIL + 98 - left}
        height={bottom - top}
        rx="22"
      />
      <text className="boundary-caption" x={left + 16} y={top + 22}>
        Your game
      </text>
    </g>
  );
}

function Port({ x, y, tone }: { x: number; y: number; tone: "java" | "bedrock" }) {
  return (
    <g className={`port ${tone}`} transform={`translate(${x} ${y})`}>
      <circle className="port-halo" r="8" />
      <path className="port-core" d="M0 -4.5L4.5 0L0 4.5L-4.5 0Z" />
    </g>
  );
}

function Client({ docked }: { docked: boolean }) {
  const x = CLIENT;
  const top = 172;
  const half = 56;
  const height = 96;
  const right = (a: number, b: number) => rightPoint(x, top, half, height, a, b);
  const left = (a: number, b: number) => leftPoint(x, top, half, height, a, b);
  const screen = faceRect(right, 0.14, 0.12, 0.9, 0.62);
  return (
    <g>
      <ellipse className="contact-shadow" cx={x + 8} cy="306" rx="82" ry="16" />
      <Box x={x} y={268} half={68} height={10} tone="graphite" />
      <Box x={x} y={top} half={half} height={height} tone="java" />
      <polygon className="client-cap" points={box(x, top, half * 0.64, 0).top} />
      <polygon className="screen-bezel" points={screen} />
      <polygon className="screen" points={faceRect(right, 0.18, 0.16, 0.86, 0.58)} />
      <g clipPath="url(#client-screen-clip)">
        <rect className="screen-scan" x={x - 4} y={top + 2} width={half + 16} height="10" rx="2" />
      </g>
      {[0.3, 0.42, 0.54].map((a, index) => (
        <polygon
          key={a}
          className="screen-pixel"
          data-tone={index === 1 ? "molten" : "java"}
          points={faceRect(right, a, 0.47, a + 0.07, 0.53)}
        />
      ))}
      <polygon className="screen-hotbar" points={faceRect(right, 0.2, 0.68, 0.84, 0.72)} />
      {[0.18, 0.34, 0.5].map((b) => {
        const [x1, y1] = left(0.24, b);
        const [x2, y2] = left(0.7, b);
        return <line key={b} className="vent" x1={x1} y1={y1} x2={x2} y2={y2} />;
      })}
      <g className="dock-core" data-hidden={!docked}>
        <polygon className="dock-band" points={faceRect(right, 0.1, 0.78, 0.9, 0.84)} />
        <polygon className="dock-band" points={faceRect(left, 0.1, 0.78, 0.9, 0.84)} />
        <circle className="dock-light" cx={x + 30} cy={top + 91} r="3" />
      </g>
    </g>
  );
}

function Anvil() {
  const x = ANVIL;
  const body = { y: 204, half: 56, height: 22 };
  return (
    <g>
      <ellipse className="contact-shadow" cx={x + 6} cy="310" rx="76" ry="15" />
      <ellipse className="forge-pool" cx={x} cy="314" rx="92" ry="20" />
      <ellipse className="forge-glow" cx={x} cy="202" rx="98" ry="52" />
      <Box x={x} y={268} half={64} height={10} tone="graphite" />
      <Box x={x} y={256} half={48} height={12} tone="copper" />
      <Box x={x} y={226} half={22} height={30} tone="steel" />
      <Box x={x} y={body.y} half={body.half} height={body.height} tone="steel" />
      <path
        className="horn"
        d={`M ${x - 54} 207 C ${x - 70} 203 ${x - 86} 205 ${x - 98} 213
            C ${x - 86} 219 ${x - 72} 224 ${x - 54} 226 Z`}
      />
      <path
        className="horn-highlight"
        d={`M ${x - 55} 208 C ${x - 71} 204 ${x - 86} 206 ${x - 96} 213`}
      />
      <polygon className="molten-rim" points={box(x, body.y, body.half * 0.78, 0).top} />
      <polygon className="molten" points={box(x, body.y, body.half * 0.58, 0).top} />
      <g>
        {Array.from({ length: 8 }, (_, index) => (
          <rect
            key={index}
            className="spark"
            x={ANVIL - 2}
            y="196"
            width="4"
            height="4"
            style={{
              "--dx": `${(index % 2 ? 1 : -1) * (14 + ((index * 23) % 48))}px`,
              "--dy": `${-52 - ((index * 37) % 58)}px`,
              "--index": index,
            }}
          />
        ))}
      </g>
    </g>
  );
}

function Server() {
  const x = SERVER;
  const top = 156;
  const half = 52;
  const height = 112;
  const right = (a: number, b: number) => rightPoint(x, top, half, height, a, b);
  return (
    <g>
      <ellipse className="contact-shadow" cx={x + 8} cy="306" rx="76" ry="15" />
      <Box x={x} y={268} half={58} height={10} tone="graphite" />
      <Box x={x} y={top} half={half} height={height} tone="bedrock" />
      <polygon className="server-cap" points={box(x, top, half * 0.74, 0).top} />
      <polygon className="server-cap-inner" points={box(x, top, half * 0.46, 0).top} />
      {[0.16, 0.36, 0.56, 0.76].map((b, row) => (
        <g key={b}>
          <polygon className="server-slot" points={faceRect(right, 0.16, b, 0.84, b + 0.11)} />
          <polygon
            className="led"
            points={faceRect(right, 0.07, b + 0.03, 0.12, b + 0.08)}
            style={{ "--index": row }}
          />
        </g>
      ))}
      <line
        className="server-seam"
        x1={right(0.5, 0.08)[0]}
        y1={right(0.5, 0.08)[1]}
        x2={right(0.5, 0.94)[0]}
        y2={right(0.5, 0.94)[1]}
      />
    </g>
  );
}

/**
 * The route a connection takes. Java packets always travel from the client to
 * the translator and Bedrock packets from the translator to the server.
 * ViaProxy runs beside the game; the Fabric setups run it inside the game.
 */
export function ForgeScene({ setup, minecraft }: { setup: Setup; minecraft?: string | undefined }) {
  const docked = setup === "fabric";
  const java = { from: CLIENT + 78, to: ANVIL - 66 };
  const bedrock = { from: ANVIL + 66, to: SERVER - 62 };
  const lanes: Lane[] = [
    { ...java, y: LANE_OUT, tone: "java" },
    { ...bedrock, y: LANE_OUT, tone: "bedrock" },
    { from: bedrock.to, to: bedrock.from, y: LANE_IN, tone: "bedrock" },
    { from: java.to, to: java.from, y: LANE_IN, tone: "java" },
  ];
  return (
    <figure className="forge-scene" data-setup={setup}>
      <svg viewBox="0 72 960 288" aria-hidden="true" focusable="false">
        <defs>
          <pattern
            id="iso-floor"
            width="64"
            height="32"
            patternUnits="userSpaceOnUse"
            patternTransform="translate(0 8)"
          >
            <path d="M0 16L32 0L64 16L32 32Z" fill="none" className="floor-line" />
          </pattern>
          <radialGradient id="floor-fade" cx="50%" cy="74%" r="58%">
            <stop offset="0" className="mask-stop" stopOpacity="0.9" />
            <stop offset="0.65" className="mask-stop" stopOpacity="0.35" />
            <stop offset="1" className="mask-stop" stopOpacity="0" />
          </radialGradient>
          <mask id="floor-mask">
            <rect width="960" height="360" fill="url(#floor-fade)" />
          </mask>
          <radialGradient id="forge-glow">
            <stop offset="0" className="glow-stop" stopOpacity="0.5" />
            <stop offset="0.55" className="glow-stop" stopOpacity="0.16" />
            <stop offset="1" className="glow-stop" stopOpacity="0" />
          </radialGradient>
          <radialGradient id="forge-pool">
            <stop offset="0" className="glow-stop" stopOpacity="0.32" />
            <stop offset="1" className="glow-stop" stopOpacity="0" />
          </radialGradient>
          <linearGradient id="client-screen-fill" x1="0" y1="0" x2="1" y2="1">
            <stop offset="0" className="client-screen-stop-start" />
            <stop offset="1" className="client-screen-stop-end" />
          </linearGradient>
          <clipPath id="client-screen-clip">
            <polygon
              points={faceRect(
                (a, b) => rightPoint(CLIENT, 172, 56, 96, a, b),
                0.18,
                0.16,
                0.86,
                0.58,
              )}
            />
          </clipPath>
        </defs>

        <rect width="960" height="360" fill="url(#iso-floor)" mask="url(#floor-mask)" />

        <GameBoundary docked={docked} />
        <Client docked={docked} />
        <Anvil />
        <Server />

        <LaneCaption x={(java.from + java.to) / 2} tone="java" />
        <LaneCaption x={(bedrock.from + bedrock.to) / 2} tone="bedrock" />
        {lanes.map((lane) => (
          <Packets key={`${lane.tone}-${lane.y}`} lane={lane} />
        ))}
        {[LANE_OUT, LANE_IN].map((y) => (
          <g key={y}>
            <Port x={java.from} y={y} tone="java" />
            <Port x={java.to} y={y} tone="java" />
            <Port x={bedrock.from} y={y} tone="bedrock" />
            <Port x={bedrock.to} y={y} tone="bedrock" />
          </g>
        ))}
      </svg>
      <figcaption className="scene-labels">
        <span className="scene-label label-client">
          <strong>
            <i className="scene-swatch java" aria-hidden="true" />
            {setupGuides[setup].client}
          </strong>
          <span>Java Edition{minecraft && docked ? ` ${minecraft}` : ""}</span>
        </span>
        <span className="scene-label label-anvil">
          <strong>
            <i className="scene-swatch molten" aria-hidden="true" />
            {docked ? "ViaFabricPlus + add-on" : "ViaProxy"}
          </strong>
          <span>{docked ? "Translates inside your game" : "Translates beside your game"}</span>
        </span>
        <span className="scene-label label-server">
          <strong>
            <i className="scene-swatch bedrock" aria-hidden="true" />
            Bedrock server
          </strong>
          <span>Bedrock {bedrockVersion}</span>
        </span>
      </figcaption>
    </figure>
  );
}
