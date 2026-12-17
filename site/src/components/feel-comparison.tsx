import { Pause, Play } from "lucide-react";
import { useRef, useState } from "react";

export function FeelComparison() {
  const pair = useRef<HTMLDivElement>(null);
  const [playing, setPlaying] = useState(false);
  const [inventory, setInventory] = useState(false);
  const [failed, setFailed] = useState(false);

  async function togglePlayback() {
    if (!pair.current) return;
    const clips = Array.from(pair.current.querySelectorAll("video"));
    if (playing) {
      for (const clip of clips) clip.pause();
      setPlaying(false);
      return;
    }
    setPlaying(true);
    setFailed(false);
    try {
      await Promise.all(clips.map((clip) => clip.play()));
      const time = Math.min(...clips.map((clip) => clip.currentTime));
      for (const clip of clips) {
        if (clip.currentTime - time > 0.05) clip.currentTime = time;
      }
    } catch (error) {
      if (error instanceof DOMException && error.name === "AbortError") return;
      for (const clip of clips) clip.pause();
      setPlaying(false);
      setFailed(true);
    }
  }

  return (
    <section id="cubecraft" className="shell-width" aria-labelledby="feel-title">
      <header>
        <div className="section-heading">
          <h2 id="feel-title">Bedrock Feel vs. Java Feel</h2>
          <p>
            Both clips replay the same CubeCraft lobby in Java Edition. Watch how the hand holds the
            game selector. Then see how Bedrock Feel opens a wide recipe panel while Java Feel keeps
            the crafting window compact.
          </p>
        </div>
        <div className="actions">
          <button
            type="button"
            className="button ghost"
            onClick={() => {
              setPlaying(false);
              setFailed(false);
              setInventory(!inventory);
            }}
          >
            {inventory ? "Show lobby" : "Show inventories"}
          </button>
          <button
            type="button"
            className="button forge"
            onClick={() => {
              void togglePlayback();
            }}
          >
            {playing ? (
              <Pause size={18} aria-hidden="true" />
            ) : (
              <Play size={18} aria-hidden="true" />
            )}
            {playing ? "Pause both" : "Play both"}
          </button>
        </div>
      </header>
      {failed && (
        <p role="alert">Playback failed. Open either screenshot below for a closer look.</p>
      )}
      <div ref={pair} key={inventory ? "inventory" : "lobby"}>
        {(["bedrock", "java"] as const).map((preset) => {
          const label = preset === "bedrock" ? "Bedrock Feel" : "Java Feel";
          const path = `/assets/cubecraft/${preset}`;
          const poster = inventory ? `${path}-inventory.webp` : `${path}.webp`;
          return (
            <figure key={preset}>
              <figcaption>
                <strong>{label}</strong>
                <a href={poster} aria-label={`Open ${label} screenshot`}>
                  Open screenshot
                </a>
              </figcaption>
              <video
                aria-label={`CubeCraft lobby and inventory with ${label}`}
                poster={poster}
                src={`${path}.webm`}
                muted
                playsInline
                preload="none"
                onEnded={() => {
                  setPlaying(false);
                  setInventory(true);
                }}
              />
            </figure>
          );
        })}
      </div>
      <p>
        With the Fabric add-on, open ViaFabricPlus → Bedrock → Feel preset to switch. We recorded
        the inventories live on CubeCraft. Some hotbar icons are missing in Bedrock Feel.
      </p>
    </section>
  );
}
