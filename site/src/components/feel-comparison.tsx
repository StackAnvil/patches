import { ChevronsLeftRight, Expand, Pause, Play, RotateCcw } from "lucide-react";
import { useEffect, useEffectEvent, useRef, useState } from "react";

const scenes = {
  Lobby: "Drag across the lodge to compare the floating signs and scoreboard.",
  Motion: "Watch the game selector rise, then compare how the inventory opens.",
  Inventory: "Compare the recipe panel on the left with Java’s compact crafting grid.",
};
type Scene = keyof typeof scenes;

export function FeelComparison() {
  const [scene, setScene] = useState<Scene>("Lobby");
  const [split, setSplit] = useState(54);
  const [playing, setPlaying] = useState(false);
  const [slow, setSlow] = useState(false);
  const [failed, setFailed] = useState(false);
  const viewport = useRef<HTMLDivElement>(null);
  const player = useRef<HTMLDivElement>(null);
  const started = useRef(false);
  const autoplay = useEffectEvent(() => {
    if (!started.current && !globalThis.matchMedia("(prefers-reduced-motion: reduce)").matches) {
      void play();
    }
  });

  useEffect(() => {
    if (scene !== "Motion") return undefined;
    started.current = false;
    const first = viewport.current?.querySelector("video");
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
  }, [scene]);

  function clips() {
    return Array.from(viewport.current?.querySelectorAll("video") ?? []);
  }
  function pause(reset = false) {
    started.current = true;
    for (const clip of clips()) {
      clip.pause();
      if (reset) clip.currentTime = 0;
    }
    setPlaying(false);
  }
  async function play() {
    started.current = true;
    if (playing) {
      pause();
      return;
    }
    const videos = clips();
    if (videos.some((v) => v.ended)) pause(true);
    setPlaying(true);
    setFailed(false);
    try {
      for (const v of videos) v.playbackRate = slow ? 0.5 : 1;
      await Promise.all(videos.map((v) => v.play()));
      const start = Math.min(...videos.map((v) => v.currentTime));
      for (const v of videos) if (v.currentTime - start > 0.05) v.currentTime = start;
    } catch (error) {
      if (error instanceof DOMException && error.name === "AbortError") return;
      pause();
      setFailed(true);
    }
  }
  return (
    <section id="cubecraft" ref={player} aria-label="Bedrock Feel vs. Java Feel">
      <div data-scene-tools="">
        <strong>CubeCraft</strong>
        <fieldset aria-label="Scene">
          {(["Lobby", "Motion", "Inventory"] as const).map((name) => (
            <button
              type="button"
              key={name}
              aria-pressed={scene === name}
              onClick={() => {
                pause();
                setScene(name);
                setFailed(false);
              }}
            >
              {name}
            </button>
          ))}
        </fieldset>
        <button
          type="button"
          aria-label="Toggle fullscreen"
          onClick={() => {
            if (document.fullscreenElement) void document.exitFullscreen();
            else if (player.current?.requestFullscreen) void player.current.requestFullscreen();
            else
              window.open(
                `/assets/cubecraft/${split >= 50 ? "bedrock" : "java"}${
                  scene === "Motion" ? ".webm" : scene === "Inventory" ? "-inventory.webp" : ".webp"
                }`,
                "_blank",
                "noopener",
              );
          }}
        >
          <Expand size={17} />
        </button>
      </div>
      <div id="feel-wipe" ref={viewport} style={{ "--split": `${split}%` }}>
        {["java", "bedrock"].map((preset) => {
          const path = `/assets/cubecraft/${preset}`;
          const label = preset === "java" ? "Java Feel" : "Bedrock Feel";
          return scene === "Motion" ? (
            <video
              key={preset}
              muted
              playsInline
              preload="none"
              poster={`${path}.webp`}
              src={`${path}.webm`}
              aria-label={`${label} gameplay`}
              onEnded={() => {
                pause();
              }}
            />
          ) : (
            <img
              key={preset}
              width="1280"
              height="720"
              alt={`${scene} on CubeCraft with ${label}`}
              src={`${path + (scene === "Inventory" ? "-inventory" : "")}.webp`}
            />
          );
        })}
        <span aria-hidden="true">
          <ChevronsLeftRight size={22} />
        </span>
        <input
          type="range"
          min="0"
          max="100"
          value={split}
          aria-label={`Compare CubeCraft ${scene.toLowerCase()} screenshots`}
          aria-valuetext={`${split}% Bedrock Feel, ${100 - split}% Java Feel`}
          onChange={(event) => {
            setSplit(event.currentTarget.valueAsNumber);
          }}
        />
      </div>
      <div data-scene-keys="">
        <button
          type="button"
          aria-pressed={split === 100}
          onClick={() => {
            setSplit(100);
          }}
        >
          Bedrock Feel
        </button>
        <button
          type="button"
          onClick={() => {
            setSplit(50);
          }}
        >
          Split view
        </button>
        <button
          type="button"
          aria-pressed={split === 0}
          onClick={() => {
            setSplit(0);
          }}
        >
          Java Feel
        </button>
      </div>
      {scene === "Motion" && (
        <div data-movie-controls="">
          <button type="button" onClick={() => void play()}>
            {playing ? <Pause size={15} /> : <Play size={15} />}
            {playing ? "Pause both" : "Play both"}
          </button>
          <button
            type="button"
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
            aria-label="Rewind both"
            onClick={() => {
              pause(true);
            }}
          >
            <RotateCcw size={15} />
          </button>
        </div>
      )}
      <p aria-live="polite">
        {failed
          ? "Playback unavailable. Select Lobby or Inventory for still images."
          : scenes[scene]}
      </p>
    </section>
  );
}
