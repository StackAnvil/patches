import { createFileRoute, Link, useHydrated } from "@tanstack/react-router";
import { useState, Suspense } from "react";
import { requireDocument } from "../lib/documents";
import { DocumentDetails } from "../lib/document-content";
import { pageHead } from "../lib/metadata";
import { bedrockVersion, site } from "../lib/site";
import { FeatureHotbar } from "../components/hotbar";

const page = requireDocument("features");
export const Route = createFileRoute("/features")({
  validateSearch: (search: Record<string, unknown>): { mix?: "inventory" | undefined } => ({
    mix: search["mix"] === "inventory" ? "inventory" : undefined,
  }),
  loader: async () => {
    await (await import("../lib/collections")).preloadDocument(page.slug);
  },
  head: () => pageHead(page, page.slug),
  component: Features,
});

const groups = [
  [
    "HUD",
    [
      ["Hotbar", "Change the layout of items, hearts and armor."],
      ["Status effect icons", "Arrange active effects in Bedrock columns."],
      ["Locator bar", "Show player indicators in the Bedrock layout.", true],
      ["Titles and subtitles", "Use Bedrock placement for countdowns and victories.", true],
      ["Notifications and recipe toasts", "Show Bedrock popups for alerts and recipes.", true],
      ["Action bar", "Show short messages above the hotbar.", true],
      ["Chat overlay", "Change how chat and kill messages stack.", true],
      ["Scoreboard sidebar", "Use Bedrock spacing for scores and team names.", true],
      ["Boss bars and HUD root", "Position progress bars with the rest of the HUD.", true],
      ["Coordinates and day counter", "Show status lines when the server enables them."],
    ],
  ],
  [
    "Menus",
    [
      ["Death screen", "Use the Bedrock respawn screen.", true],
      ["Inventory screens", "Open Bedrock containers and crafting menus.", true],
      ["Screen animations", "Animate menu transitions."],
      ["Fonts", "Use Bedrock glyphs and text spacing."],
    ],
  ],
  [
    "Players",
    [
      ["Custom entity models", "Draw pack-defined characters such as lobby selectors.", true],
      ["Mob models", "Use Bedrock shapes for supported creatures."],
      ["Player skins and geometry", "Show custom player shapes and skin layers.", true],
      ["Equipment models", "Wear pack-defined hats and accessories."],
      ["Player animations", "Change how players move and pose."],
      ["Server animations", "Play animation sequences from resource packs.", true],
      ["Emotes", "See other players perform supported emotes.", true],
      ["Name tags", "Use Bedrock labels above players and NPCs."],
    ],
  ],
  [
    "World",
    [
      ["Sound playback", "Use Bedrock sounds for supported events.", true],
      ["Particle effects", "Render supported trails and particle emitters.", true],
      ["Fog", "Follow server fog changes.", true],
      ["Lighting and sky", "Change shadows, daylight and torchlight."],
    ],
  ],
  [
    "Controls",
    [
      ["Camera and field of view", "Follow Bedrock camera movement and zoom."],
      [
        "Item use timing and edge placement",
        "Repeat held clicks at Bedrock speed and place blocks past an edge.",
      ],
      ["Allow camera shake", "Let scripted effects move the camera."],
      ["Mouse sensitivity", "Use the Bedrock response curve when aiming."],
      ["Always use Java hand", "Keep Java first-person rendering. Bedrock Feel turns this off."],
    ],
  ],
] as const;
const proxyNotes = {
  HUD: "The server pack can change hotbar sprites. Java still positions the scoreboard, chat and titles.",
  Menus: "Slot highlights, armor hints and fonts can change. Your inventory keeps its Java layout.",
  Players: "Display entities can show custom models. Players keep Java poses and name tags.",
  World:
    "Bedrock mode changes daylight and biome fog. Enhanced adds a lightmap shader and adjusts block light in corners.",
  Controls:
    "You keep Java mouse sensitivity and hand motion. Enhanced can show camera fades and zoom.",
} satisfies Record<(typeof groups)[number][0], string>;

const hand = "Always use Java hand";
const names = groups.flatMap(([, items]) => items.map(([name]) => name));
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
    <section id="feel-examples" aria-labelledby="examples-title">
      <h2 id="examples-title">Try a custom mix</h2>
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
          {["Bedrock Feel", "Java Feel"].map((label, index) => (
            <div key={label}>
              <strong>{label}</strong>
              <p>{index === 0 ? example.bedrock : example.java}</p>
            </div>
          ))}
        </div>
        <p>{example.mix}</p>
      </div>
    </section>
  );
}

function Features() {
  const { mix } = Route.useSearch();
  const inventory = useHydrated() && mix === "inventory";
  return <Planner key={inventory ? "inventory" : "default"} inventory={inventory} />;
}

function Planner({ inventory }: { inventory: boolean }) {
  const [selected, setSelected] = useState<ReadonlySet<string>>(() =>
    inventory
      ? new Set([hand, "Inventory screens"])
      : new Set(names.filter((name) => name !== hand)),
  );
  const [group, setGroup] = useState<keyof typeof proxyNotes>(inventory ? "Menus" : "HUD");
  const [focus, setFocus] = useState(inventory ? "Inventory screens" : "Hotbar");
  const reference = [
    ["Inventory screens", "inventory"],
    ["Hotbar", "hotbar"],
    ["Scoreboard sidebar", "scoreboard"],
    ["Player skins and geometry", "players"],
    ["Custom entity models", "signs"],
  ].find(([name]) => name === focus);
  const overrides = names.filter((name) => selected.has(name) === (name === hand));
  const java = overrides.length > names.length / 2;
  const changes = java ? names.filter((name) => !overrides.includes(name)) : overrides;
  return (
    <main id="main-content">
      <div className="shell-width" data-planner="">
        <h1>Choose your Feel settings</h1>
        <Suspense fallback={null}>
          <DocumentDetails slug={page.slug} />
        </Suspense>
        <div data-planner-grid="">
          <div>
            <fieldset data-setting-groups="" aria-label="Settings category">
              {groups.map(([label]) => (
                <button
                  key={label}
                  type="button"
                  aria-pressed={group === label}
                  onClick={() => {
                    setGroup(label);
                    setFocus(
                      label === "Menus"
                        ? "Inventory screens"
                        : label === "Players"
                          ? "Player skins and geometry"
                          : label === "HUD"
                            ? "Hotbar"
                            : "",
                    );
                  }}
                >
                  {label}
                </button>
              ))}
            </fieldset>
            {groups.map(([label, items]) => (
              <fieldset key={label} hidden={group !== label}>
                <legend className="sr-only">{label}</legend>
                {items.map(([name, description, reconnect]) => (
                  <label key={name}>
                    <span>
                      <strong>{name}</strong>
                      {reconnect && <small>Reconnect</small>}
                      <span>{description}</span>
                    </span>
                    <input
                      type="checkbox"
                      aria-label={name}
                      checked={selected.has(name)}
                      onChange={() => {
                        setFocus(name);
                        const next = new Set(selected);
                        if (next.has(name)) next.delete(name);
                        else next.add(name);
                        setSelected(next);
                      }}
                    />
                  </label>
                ))}
              </fieldset>
            ))}
          </div>
          <aside>
            {reference && (
              <figure>
                <img
                  src={`/assets/cubecraft/${selected.has(focus) ? "bedrock" : "java"}-${reference[1]}.webp`}
                  alt={`CubeCraft ${focus}`}
                />
                <figcaption>
                  {selected.has(focus) ? "Bedrock" : "Java"} Feel preset capture
                </figcaption>
              </figure>
            )}
            <h2>{changes.length > 0 ? "Custom" : java ? "Java Feel" : "Bedrock Feel"}</h2>
            <p>Plan your settings here, then apply them in the game.</p>
            <div data-setting-groups="">
              <button
                type="button"
                aria-pressed={changes.length === 0 && !java}
                onClick={() => {
                  setSelected(new Set(names.filter((n) => n !== hand)));
                }}
              >
                Bedrock preset
              </button>
              <button
                type="button"
                aria-pressed={changes.length === 0 && java}
                onClick={() => {
                  setSelected(new Set([hand]));
                }}
              >
                Java preset
              </button>
            </div>
            <div aria-live="polite">
              <strong>Start with {java ? "Java" : "Bedrock"} Feel</strong>
              {changes.length > 0 && (
                <ul>
                  {changes.map((n) => (
                    <li key={n}>
                      {selected.has(n) ? "Enable" : "Disable"} {n}
                    </li>
                  ))}
                </ul>
              )}
            </div>
            <Link to="/releases/" search={{ setup: "fabric" }}>
              Get the Fabric add-on →
            </Link>
            <p>
              <strong>Vanilla Java with ViaProxy</strong>
              <br />
              {proxyNotes[group]}
            </p>
          </aside>
        </div>
        <p>
          The{" "}
          <Link to="/" hash="cubecraft">
            CubeCraft comparison
          </Link>{" "}
          shows both presets. Some hotbar icons are missing in the Bedrock inventory capture.
        </p>
        <PresetExamples />
      </div>
      <section className="works-section" aria-labelledby="what-works">
        <div className="shell-width works-layout">
          <div className="works-intro">
            <div className="section-heading">
              <h2 id="what-works">What you can do</h2>
              <p>
                StackAnvil targets Bedrock {bedrockVersion}. Pick a slot to see what it translates.
              </p>
            </div>
            <aside className="experimental-note" aria-label="Experimental builds">
              <p>
                <strong>Still experimental.</strong> Some Bedrock behavior still fails or looks
                different, and no area matches the Bedrock game exactly yet.
              </p>
              <p className="note-links">
                <a href={site.coverage}>Known gaps</a>
                <a href={site.issues}>Report a problem</a>
              </p>
            </aside>
          </div>
          <FeatureHotbar />
        </div>
      </section>
    </main>
  );
}
