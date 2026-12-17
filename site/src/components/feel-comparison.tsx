import { ChevronsLeftRight, Expand, Pause, Play, RotateCcw } from "lucide-react";
import { useEffect, useEffectEvent, useRef, useState } from "react";

const presets = [
  {
    label: "Bedrock Feel",
    path: "/assets/cubecraft/bedrock",
    hand: "Watch the bare hand low on the right, then look for the wide recipe panel when the inventory opens.",
    inventory:
      "Recipe search opens beside the crafting grid. In this capture the bottom row shows the stack count, but several item icons are missing.",
  },
  {
    label: "Java Feel",
    path: "/assets/cubecraft/java",
    hand: "The purple sleeve reaches higher into view. The inventory opens in a single window at the center.",
    inventory:
      "The compact window keeps the hotbar icons visible. The green recipe book opens the recipe list.",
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
          alt="CubeCraft lobby in Java Feel, with a compact scoreboard and no floating game signs"
        />
        <img
          src="/assets/cubecraft/bedrock.webp"
          width="1280"
          height="720"
          loading="lazy"
          alt="CubeCraft in Bedrock Feel with floating game signs and a larger scoreboard logo"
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
        Drag the divider across the lodge to compare the floating signs. Then look at the light on
        the snowy hills and the size of the scoreboard.
      </p>
    </figure>
  );
}

function PairedClips() {
  const pair = useRef<HTMLDivElement>(null);
  const [playing, setPlaying] = useState(false);
  const [slow, setSlow] = useState(false);
  const [position, setPosition] = useState(0);
  const [duration, setDuration] = useState(0);
  const [failed, setFailed] = useState(false);

  const started = useRef(false);
  const autoplay = useEffectEvent(() => {
    if (!started.current && !globalThis.matchMedia("(prefers-reduced-motion: reduce)").matches) {
      void togglePlayback(true);
    }
  });

  useEffect(() => {
    const first = pair.current?.querySelector("video");
    if (!first || !("IntersectionObserver" in globalThis)) return undefined;
    const observer = new IntersectionObserver(
      ([entry]) => {
        if (!entry || entry.intersectionRatio < 0.5) return;
        observer.disconnect();
        autoplay();
      },
      { threshold: 0.5 },
    );
    observer.observe(first);
    return () => {
      observer.disconnect();
    };
  }, []);

  function clips() {
    return Array.from(pair.current?.querySelectorAll("video") ?? []);
  }

  function syncDuration() {
    const length = Math.min(...clips().map((clip) => clip.duration));
    if (Number.isFinite(length)) setDuration(length);
  }

  function pause(reset = false) {
    for (const clip of clips()) {
      clip.pause();
      if (reset) clip.currentTime = 0;
    }
    setPlaying(false);
  }

  async function togglePlayback(automatic = false) {
    started.current = true;
    if (playing) {
      pause();
      return;
    }
    const videos = clips();
    if (videos.some((clip) => clip.ended)) {
      for (const clip of videos) clip.currentTime = 0;
    }
    syncDuration();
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
      if (!automatic) setFailed(true);
    }
  }

  return (
    <div id="feel-motion">
      <header>
        <h3>From the hotbar to third person</h3>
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
      <p>
        Play both 20-second clips together. Scrub to 5 seconds for the inventory or 12 seconds for
        the third-person view.
      </p>
      <label data-feel-seek>
        <span>Both clips</span>
        <input
          type="range"
          min={0}
          max={duration}
          step={0.05}
          disabled={!duration}
          value={position}
          aria-label="Seek both clips"
          onChange={({ currentTarget }) => {
            const time = currentTarget.valueAsNumber;
            for (const clip of clips()) clip.currentTime = time;
            setPosition(time);
          }}
        />
        <span>
          {Math.floor(position)}s / {Math.round(duration)}s
        </span>
      </label>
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
              preload="metadata"
              onLoadedMetadata={syncDuration}
              ref={(video) => {
                if (video) video.muted = true;
                if (video?.readyState) syncDuration();
              }}
              onTimeUpdate={({ currentTarget }) => {
                if (currentTarget === clips()[0]) setPosition(currentTarget.currentTime);
              }}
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

const scenes = [
  {
    id: "signs",
    link: "Game signs",
    title: "Find the game entrances",
    width: 800,
    height: 260,
    text: [
      "CubeCraft’s floating signs mark each entrance. Look for EggWars in purple and BedWars in red.",
      "The signs disappear when custom entity models are off. The small labels above the characters remain visible.",
    ],
  },
  {
    id: "scoreboard",
    link: "Scoreboard",
    title: "Read the lobby scoreboard",
    width: 360,
    height: 246,
    text: [
      "The large CubeCraft logo sits above the player details. Each line has more space around it.",
      "The smaller logo and tighter rows leave more of the lobby visible below the scores.",
    ],
  },
  {
    id: "players",
    link: "Players",
    title: "Turn the camera around",
    width: 800,
    height: 450,
    text: [
      "Look at the blue shirt in the center and the custom outfits around it. Bedrock Feel accepts the server’s skin geometry.",
      "The same account wears a purple jacket here. Java Feel uses the Java skin and leaves Bedrock skin geometry off.",
    ],
  },
  {
    id: "hotbar",
    link: "Hotbar",
    title: "Follow the items into the inventory",
    width: 480,
    height: 112,
    text: [
      "The controller, shirt and snowballs all appear on the Bedrock hotbar. Check those first three slots again below.",
      "The Java hotbar has the same items in the same order. Switching presets keeps the server’s slot assignments.",
    ],
  },
  {
    id: "inventory",
    link: "Compare inventories",
    title: "Open the inventory",
    width: 860,
    height: 484,
    text: presets.map(({ inventory }) => inventory),
  },
];

function Scene({ scene }: { scene: (typeof scenes)[number] }) {
  return (
    <section id={`feel-${scene.id}`} aria-labelledby={`heading-${scene.id}`} data-feel-scene>
      <h3 id={`heading-${scene.id}`}>{scene.title}</h3>
      <div data-feel-pair>
        {presets.map(({ label, path }, index) => {
          const image = `${path}-${scene.id}`;
          return (
            <figure key={path}>
              <figcaption>
                <strong>{label}</strong>
                <Screenshot label={`${label} ${scene.id}`} path={image} />
              </figcaption>
              <img
                src={`${image}.webp`}
                loading="lazy"
                width={scene.width}
                height={scene.height}
                alt={`${label} on CubeCraft. ${scene.text[index]}`}
              />
              <p>{scene.text[index]}</p>
            </figure>
          );
        })}
      </div>
    </section>
  );
}

const examples = [
  {
    label: "Hotbar and HUD",
    title: "Keep the hotbar. Switch the scoreboard.",
    bedrock:
      "Bedrock draws the hotbar and selected slot. Server titles, chat and the scoreboard use the Bedrock layout.",
    java: "Java draws the item slots, titles and scoreboard. The server still supplies the scores and messages.",
    mix: "Start with Java Feel and turn on Bedrock hotbar. The slots change immediately. Turn on Bedrock scoreboard sidebar and rejoin to switch the scores too.",
  },
  {
    label: "Players and mobs",
    title: "Look past the player skin",
    bedrock:
      "The add-on can display Bedrock skin geometry, custom entities, equipment and server animations.",
    java: "Java uses its own models where it can. A server’s custom character or emote may have no Java equivalent.",
    mix: "Start with Bedrock Feel and switch off Bedrock player animations. Press F5 to watch your character move while keeping custom skins and models.",
  },
  {
    label: "World effects",
    title: "Separate the sky from the fog",
    bedrock: "Bedrock lighting and sky work alongside the server’s fog, particles and sounds.",
    java: "Java lights the scene and draws the fog. The add-on stops requesting Bedrock particle and sound effects.",
    mix: "Start with Java Feel and turn on Bedrock lighting and sky. Compare the paving and skyline right away. Rejoin only if you also change fog, sounds or particles.",
  },
] as const;

function PresetExamples() {
  const [selected, setSelected] = useState(0);
  const example = examples[selected] ?? examples[0];
  return (
    <section id="feel-examples" className="shell-width" aria-labelledby="examples-title">
      <h3 id="examples-title">What changes when you switch?</h3>
      <fieldset className="actions" aria-label="Choose a preset example">
        {examples.map(({ label }, index) => (
          <button
            key={label}
            type="button"
            className="button ghost"
            aria-pressed={selected === index}
            onClick={() => {
              setSelected(index);
            }}
          >
            {label}
          </button>
        ))}
      </fieldset>
      <div aria-live="polite">
        <h4>{example.title}</h4>
        <div data-feel-pair>
          {presets.map(({ label, path }, index) => (
            <div key={path}>
              <strong>{label}</strong>
              <p>{index === 0 ? example.bedrock : example.java}</p>
            </div>
          ))}
        </div>
        <p>
          <strong>Try a custom mix. </strong>
          {example.mix}
        </p>
      </div>
    </section>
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
          Play CubeCraft in Java Edition with either preset. Start with the same view of the lobby,
          then compare the scoreboard, player skins and inventory.
        </p>
        <nav aria-label="Compare feel presets">
          <a href="#feel-motion">Watch clips</a>
          {scenes.map(({ id, link }) => (
            <a key={id} href={`#feel-${id}`}>
              {link}
            </a>
          ))}
          <a href="#feel-examples">Custom mixes</a>
          <a href="#feel-settings">Explore 27 settings</a>
        </nav>
      </header>
      <LobbyComparison />
      <PairedClips />
      {scenes.map((scene) => (
        <Scene key={scene.id} scene={scene} />
      ))}
      <p className="shell-width" data-feel-note>
        We recorded both presets live on CubeCraft with the Fabric add-on for Minecraft 26.4. The
        videos and inventory views come from separate visits. For the divider and game signs, we
        replayed the Bedrock Feel session in Java Feel to match the camera position. We hid the
        account name on the scoreboard.
      </p>
      <PresetExamples />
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
