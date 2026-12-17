import { ChevronsLeftRight, Expand, Pause, Play, RotateCcw } from "lucide-react";
import { useRef, useState } from "react";

const presets = [
  {
    label: "Bedrock Feel",
    path: "/assets/cubecraft/bedrock",
    hand: "The hand sits lower in the frame. Watch the game selector as it comes into view.",
    inventory: "The recipe search stays open beside your character, armor slots and crafting grid.",
  },
  {
    label: "Java Feel",
    path: "/assets/cubecraft/java",
    hand: "The hand reaches higher up the screen. Follow the selector as it settles into place.",
    inventory:
      "The crafting window sits in the center. The green recipe book opens the recipe list.",
  },
];

function LobbyComparison() {
  const [split, setSplit] = useState(50);
  return (
    <figure id="feel-lobby" className="shell-width">
      <figcaption>
        <strong>Bedrock Feel</strong>
        <strong>Java Feel</strong>
      </figcaption>
      <div id="feel-wipe" style={{ "--split": `${split}%` }}>
        <img
          src="/assets/cubecraft/java.webp"
          width="1280"
          height="720"
          loading="lazy"
          alt="CubeCraft lobby in Java Feel, with a raised hand and shadows across the plaza"
        />
        <img
          src="/assets/cubecraft/bedrock.webp"
          width="1280"
          height="720"
          loading="lazy"
          alt="The same lobby in Bedrock Feel, with a lower hand and brighter paving"
        />
        <span aria-hidden="true">
          <ChevronsLeftRight size={24} />
        </span>
        <input
          type="range"
          min="0"
          max="100"
          value={split}
          aria-label="Compare CubeCraft lobby screenshots"
          aria-valuetext={`${split}% Bedrock Feel, ${100 - split}% Java Feel`}
          onChange={(event) => {
            setSplit(event.currentTarget.valueAsNumber);
          }}
        />
      </div>
      <p>
        Drag the divider across the stone floor to compare the shadows. Move it over the hand on the
        right to see how its position changes.
      </p>
    </figure>
  );
}

function PairedClips() {
  const pair = useRef<HTMLDivElement>(null);
  const [playing, setPlaying] = useState(false);
  const [slow, setSlow] = useState(false);
  const [failed, setFailed] = useState(false);

  function clips() {
    return Array.from(pair.current?.querySelectorAll("video") ?? []);
  }

  function pause(reset = false) {
    for (const clip of clips()) {
      clip.pause();
      if (reset) clip.currentTime = 0;
    }
    setPlaying(false);
  }

  async function togglePlayback() {
    if (playing) {
      pause();
      return;
    }
    const videos = clips();
    if (videos.some((clip) => clip.ended)) {
      for (const clip of videos) clip.currentTime = 0;
    }
    setPlaying(true);
    setFailed(false);
    try {
      for (const clip of videos) clip.playbackRate = slow ? 0.5 : 1;
      await Promise.all(videos.map((clip) => clip.play()));
      const time = Math.min(...videos.map((clip) => clip.currentTime));
      for (const clip of videos) {
        if (clip.currentTime - time > 0.05) clip.currentTime = time;
      }
    } catch (error) {
      if (error instanceof DOMException && error.name === "AbortError") return;
      pause();
      setFailed(true);
    }
  }

  return (
    <div id="feel-motion">
      <header>
        <h3>Watch the game selector</h3>
        <div className="actions">
          <button type="button" className="button forge" onClick={() => void togglePlayback()}>
            {playing ? (
              <Pause size={18} aria-hidden="true" />
            ) : (
              <Play size={18} aria-hidden="true" />
            )}
            {playing ? "Pause both" : "Play both"}
          </button>
          <button
            type="button"
            className="button ghost"
            aria-pressed={slow}
            onClick={() => {
              for (const clip of clips()) clip.playbackRate = slow ? 1 : 0.5;
              setSlow(!slow);
            }}
          >
            Half speed
          </button>
          <button
            type="button"
            className="button ghost"
            aria-label="Rewind both"
            onClick={() => {
              pause(true);
            }}
          >
            <RotateCcw size={18} aria-hidden="true" />
          </button>
        </div>
      </header>
      <p>Play both 11-second clips together or switch to half speed for a 22-second view.</p>
      {failed && <p role="alert">Playback failed. Open either screenshot for a closer look.</p>}
      <div ref={pair} data-feel-pair>
        {presets.map(({ label, path, hand }) => (
          <figure key={path}>
            <figcaption>
              <strong>{label}</strong>
              <Screenshot label={label} path={path} />
            </figcaption>
            <video
              aria-label={`CubeCraft lobby and inventory with ${label}`}
              poster={`${path}.webp`}
              src={`${path}.webm`}
              muted
              playsInline
              preload="none"
              onEnded={() => {
                pause();
              }}
            />
            <p>{hand}</p>
          </figure>
        ))}
      </div>
    </div>
  );
}

function Screenshot({ label, path }: { label: string; path: string }) {
  return (
    <a href={`${path}.webp`} aria-label={`Open ${label} screenshot`}>
      <Expand size={16} aria-hidden="true" />
      Full size
    </a>
  );
}

const differences = [
  [
    "On screen",
    "Hotbar, coordinates and day counter, fonts and name tags",
    "Locator bar, titles and subtitles, action bar, chat overlay, scoreboard, boss bars and server HUD",
  ],
  ["Menus", "Screen animations", "Inventory and death screens"],
  [
    "Players and mobs",
    "Mob models, equipment models and player animations",
    "Custom entity models, player skins and geometry, server animations and emotes",
  ],
  [
    "World and controls",
    "Lighting and sky, first-person hand, camera shake and mouse sensitivity",
    "Fog, sounds and particles",
  ],
];

export function FeelComparison() {
  return (
    <section id="cubecraft" aria-labelledby="feel-title">
      <header className="shell-width">
        <h2 id="feel-title">Bedrock Feel vs. Java Feel</h2>
        <p>
          One CubeCraft lobby, two ways to play it in Java Edition. Compare the lighting, watch the
          same item in motion, then open both inventories side by side.
        </p>
        <nav aria-label="Compare feel presets">
          <a href="#feel-motion">Watch clips</a>
          <a href="#feel-inventory">Compare inventories</a>
          <a href="#feel-settings">Explore 27 settings</a>
        </nav>
      </header>
      <LobbyComparison />
      <PairedClips />
      <div id="feel-inventory">
        <h3>Open the inventory</h3>
        <div data-feel-pair>
          {presets.map(({ label, path, inventory }) => (
            <figure key={path}>
              <figcaption>
                <strong>{label}</strong>
                <Screenshot label={`${label} inventory`} path={`${path}-inventory`} />
              </figcaption>
              <img
                src={`${path}-inventory.webp`}
                loading="lazy"
                width="768"
                height="432"
                alt={`${label} on CubeCraft. ${inventory}`}
              />
              <p>{inventory}</p>
            </figure>
          ))}
        </div>
        <p data-feel-note>
          These captures predate the expanded presets. The lobby uses the same replay for both
          views. The inventory screens were recorded live on CubeCraft, where some Bedrock hotbar
          icons were missing.
        </p>
      </div>
      <div id="feel-settings" className="shell-width">
        <h3>Mix your own preset</h3>
        <p>
          In the Fabric add-on, open <strong>ViaFabricPlus → Bedrock → Feel preset</strong>. Choose
          Bedrock or Java, then change any of the 27 settings to make a Custom mix.
        </p>
        <p>
          Want Java mouse controls with Bedrock menus? Start with Java Feel, turn on Bedrock
          inventory screens, then reconnect. Your mouse sensitivity and first-person hand stay on
          Java.
        </p>
        <table>
          <caption className="sr-only">When individual feel settings take effect</caption>
          <thead>
            <tr>
              <th scope="col">Feature</th>
              <th scope="col">Changes immediately</th>
              <th scope="col">Reconnect to apply</th>
            </tr>
          </thead>
          <tbody>
            {differences.map(([group, live, reconnect]) => (
              <tr key={group}>
                <th scope="row">{group}</th>
                <td data-timing="Changes immediately">{live}</td>
                <td data-timing="Reconnect to apply">{reconnect}</td>
              </tr>
            ))}
          </tbody>
        </table>
        <p data-feel-note>
          When you join, the add-on tells ViaBedrock which features to send. Java Feel uses Java
          alternatives where available. Some server effects have no Java equivalent. Both presets
          keep your UI scale and caption preferences.
        </p>
      </div>
    </section>
  );
}
