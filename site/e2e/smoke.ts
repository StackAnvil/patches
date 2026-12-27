import { expect, test } from "@playwright/test";

test("shared download links hydrate, select a setup, and survive browser history", async ({
  page,
}) => {
  const errors: string[] = [];
  const failed: string[] = [];
  page.on("pageerror", (error) => errors.push(error.message));
  page.on("requestfailed", (request) => failed.push(request.url()));
  await page.goto("/releases/?setup=fabric");
  await expect(page.getByRole("radio", { name: /Fabric mods/u })).toBeChecked();
  await expect(
    page.getByRole("heading", { name: "Two matching mods, or one modpack.", exact: true }),
  ).toBeVisible();
  await page.getByRole("radio", { name: /ViaProxy/u }).check();
  await expect(
    page.getByRole("heading", { name: "Your regular client. One proxy.", exact: true }),
  ).toBeVisible();
  await page.goBack();
  await expect(page.getByRole("radio", { name: /Fabric mods/u })).toBeChecked();
  await page.reload();
  await expect(page.getByRole("radio", { name: /Fabric mods/u })).toBeChecked();
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true);
  expect(errors).toEqual([]);
  expect(failed).toEqual([]);
});

test("an unknown shared setup falls back to the Fabric mods", async ({ page }) => {
  const errors: string[] = [];
  page.on("pageerror", (error) => errors.push(error.message));
  page.on("console", (message) => {
    if (message.type() === "error") errors.push(message.text());
  });
  await page.goto("/releases/?setup=bogus");
  await expect(page.getByRole("radio", { name: /Fabric mods/u })).toBeChecked();
  await expect(page.getByRole("link", { name: "Read the installation guide" })).toHaveAttribute(
    "href",
    "/getting-started/#use-viafabricplus-and-the-bedrock-add-on",
  );
  expect(errors).toEqual([]);
});

test("the Fabric setup offers both mods or the modpack, also from old modpack links", async ({
  page,
}) => {
  await page.goto("/releases/?setup=modpack");
  await expect(page.getByRole("radio", { name: /Fabric mods/u })).toBeChecked();
  await expect(page).toHaveURL(/\?setup=fabric$/u);
  const mods = page.getByRole("region", { name: "Download both mods", exact: true });
  await expect(mods.getByRole("link")).toHaveText([/ViaFabricPlus-.+\.jar/u, /\.jar/u]);
  const modpack = page.getByRole("region", { name: "Download the modpack", exact: true });
  await expect(modpack.getByRole("link", { name: /^Download Client modpack/u })).toHaveAttribute(
    "href",
    /\.mrpack$/u,
  );
});

test("static search opens the matching guide section without a server", async ({ page }) => {
  const errors: string[] = [];
  page.on("pageerror", (error) => errors.push(error.message));
  await page.goto("/");
  await page.getByRole("button", { name: "Search docs", exact: true }).click();
  await page.getByRole("combobox", { name: "Search", exact: true }).fill("Realms");
  const result = page
    .getByRole("option")
    .filter({ hasText: "To join a friend, Realm, or LAN world" });
  await result.click();
  await expect(page).toHaveURL(/\/getting-started\/#use-viafabricplus-and-the-bedrock-add-on$/u);
  await expect(
    page.getByRole("heading", { name: "Play on Bedrock from Java Edition", exact: true }),
  ).toBeVisible();
  expect(errors).toEqual([]);
});

test("theme preferences persist and missing pages remain useful", async ({ page }) => {
  const errors: string[] = [];
  page.on("pageerror", (error) => errors.push(error.message));
  await page.goto("/");
  await expect(page.locator("html")).toHaveClass("dark");
  await page.getByRole("button", { name: "Toggle color theme", exact: true }).click();
  await expect(page.locator("html")).toHaveClass("light");
  await page.reload();
  await expect(page.locator("html")).toHaveClass("light");
  const response = await page.goto("/missing-guide/");
  expect(response?.status()).toBe(404);
  await expect(page.getByRole("heading", { name: "Page not found", exact: true })).toBeVisible();
  await expect(page.locator('meta[name="robots"]')).toHaveAttribute("content", "noindex");
  await page.getByRole("link", { name: "Go to homepage", exact: true }).click();
  await expect(
    page.getByRole("heading", { name: "Play Bedrock servers from Java Edition", exact: true }),
  ).toBeVisible();
  expect(errors).toEqual([]);
});

test.describe("guide navigation on a wide screen", () => {
  test.use({ viewport: { width: 1440, height: 1000 } });

  test("the guide sidebar starts on the header logo edge", async ({ page }) => {
    await page.goto("/projects/");
    const logo = await page
      .getByRole("link", { name: "StackAnvil home", exact: true })
      .boundingBox();
    const item = await page
      .locator("#nd-sidebar")
      .getByRole("link", { name: "Projects", exact: true })
      .boundingBox();
    expect(Math.abs((logo?.x ?? 0) - (item?.x ?? Infinity))).toBeLessThanOrEqual(1);
  });
});

test("the skip link on a guide page passes the header and the sidebar", async ({ page }) => {
  await page.goto("/projects/");
  await page.keyboard.press("Tab");
  const skip = page.getByRole("link", { name: "Skip to content", exact: true });
  await expect(skip).toBeFocused();
  await page.keyboard.press("Enter");
  await page.keyboard.press("Tab");
  expect(await page.evaluate(() => document.activeElement?.closest("#nd-page") !== null)).toBe(
    true,
  );
});

test.describe("guide navigation on a phone", () => {
  test.use({ viewport: { width: 390, height: 664 } });

  test("the site header opens the guide drawer, which closes from its own button", async ({
    page,
  }) => {
    await page.goto("/projects/");
    const drawer = page.locator("#nd-sidebar-mobile");
    // A click before hydration does nothing, so retry until the drawer opens.
    await expect(async () => {
      // One banner: Fumadocs adds no second bar above the page.
      await page
        .getByRole("banner")
        .getByRole("button", { name: "Open Sidebar", exact: true })
        .click();
      await expect(drawer.getByRole("link", { name: "Projects", exact: true })).toBeVisible({
        timeout: 1000,
      });
    }).toPass();
    await drawer.getByRole("button", { name: "Close Sidebar", exact: true }).click();
    await expect(drawer).toBeHidden();
  });
});

test("patch stacks explain their blocks without hover", async ({ page, hasTouch }) => {
  await page.goto("/projects/");
  const stack = page.locator(".patch-stack").first();
  const readout = stack.locator(".patch-readout");
  await expect(readout).toHaveText(/^\d+ features? · /u);
  const block = stack.locator(".patch-block").first();
  await block.scrollIntoViewIfNeeded();
  await (hasTouch ? block.tap() : block.hover());
  await expect(block).toHaveAttribute("data-active", "true");
  await expect(readout).toHaveText(/^[a-z]+(\([^)]+\))?: \S/u);
});

test("the feature hotbar shows one feature at a time while all stay in the page", async ({
  page,
}) => {
  await page.goto("/features/");
  const panels = page.getByRole("tabpanel", { includeHidden: true });
  await expect(panels).toHaveCount(9);
  const skins = page.getByRole("tab", { name: "Skins", exact: true });
  // A click before hydration does nothing, so retry until the slot is selected.
  await expect(async () => {
    await skins.click();
    await expect(skins).toHaveAttribute("aria-selected", "true", { timeout: 1000 });
  }).toPass();
  await expect(page.getByRole("tabpanel")).toHaveCount(1);
  await expect(page.getByRole("tabpanel")).toHaveAccessibleName("Skins");
});

test("the CubeCraft comparison plays and pauses both presets together", async ({ page }) => {
  await page.goto("/#cubecraft");
  const comparison = page.getByRole("region", { name: /Bedrock Feel vs\. Java Feel/u });
  const clips = comparison.locator("video");

  const slider = comparison.getByRole("slider", { name: "Compare CubeCraft lobby screenshots" });
  await slider.press("End");
  await expect(slider).toHaveAttribute("aria-valuetext", "100% Bedrock Feel, 0% Java Feel");
  await slider.press("Home");
  await expect(slider).toHaveAttribute("aria-valuetext", "0% Bedrock Feel, 100% Java Feel");
  await comparison.getByRole("button", { name: "Motion" }).click();
  await expect(clips).toHaveCount(2);
  await comparison.getByRole("button", { name: "Half speed" }).click();
  await expect(comparison.getByRole("button", { name: "Pause both" })).toBeVisible();
  for (const clip of await clips.all()) {
    await expect(clip).toHaveJSProperty("playbackRate", 0.5);
    await expect
      .poll(() => clip.evaluate((video: HTMLVideoElement) => video.currentTime))
      .toBeGreaterThan(0);
  }
  await comparison.getByRole("button", { name: "Pause both" }).click();
  for (const clip of await clips.all()) await expect(clip).toHaveJSProperty("paused", true);
  await comparison.getByRole("button", { name: "Rewind both" }).click();
  for (const clip of await clips.all()) await expect(clip).toHaveJSProperty("currentTime", 0);
  await comparison.getByRole("button", { name: "Inventory" }).click();
  const inventories = comparison.locator("img");
  await expect(inventories).toHaveCount(2);
  for (const image of await inventories.all())
    await expect(image).toHaveJSProperty("naturalWidth", 860);
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true);
});

test("plan a mix of Java controls and Bedrock inventory screens", async ({ page }) => {
  await page.goto("/");
  await page.getByRole("link", { name: /Explore all settings/u }).click();
  await expect(page.getByText("Enable Inventory screens")).toBeVisible();
  await expect(page.getByText("Bedrock Feel preset capture")).toBeVisible();
  await page.getByRole("button", { name: "Java preset" }).click();
  await expect(page.getByText("Java Feel preset capture")).toBeVisible();
  await page.getByRole("checkbox", { name: "Inventory screens" }).check();
  await expect(page.getByText("Enable Inventory screens")).toBeVisible();
  await page.getByRole("button", { name: "Controls", exact: true }).click();
  await expect(page.getByRole("checkbox", { name: "Always use Java hand" })).toBeChecked();
  await expect(page.getByRole("checkbox", { name: "Mouse sensitivity" })).not.toBeChecked();
  const placement = page.getByRole("checkbox", { name: "Item use timing and edge placement" });
  await expect(placement).not.toBeChecked();
  await placement.check();
  await expect(page.getByText("Enable Item use timing and edge placement")).toBeVisible();
  await expect(page.getByRole("checkbox", { name: "Camera and field of view" })).not.toBeChecked();
  await page.getByRole("button", { name: "Bedrock preset" }).click();
  await expect(placement).toBeChecked();
  await page.getByRole("button", { name: "HUD", exact: true }).click();
  await expect(page.getByRole("checkbox", { name: "Status effect icons" })).toBeChecked();
  await expect(
    page.getByRole("checkbox", { name: "Notifications and recipe toasts" }),
  ).toBeChecked();
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true);
});
test("CubeCraft custom mixes explain what to change and when to reconnect", async ({ page }) => {
  await page.goto("/features/#feel-examples");
  const examples = page.locator("#feel-examples");
  await expect(examples).toContainText("Bedrock scoreboard sidebar");
  await examples.getByRole("button", { name: "Players and mobs" }).click();
  await expect(examples).toContainText("Press F5");
  await examples.getByRole("button", { name: "World effects" }).click();
  await expect(examples).toContainText("Rejoin only if");
  await expect(examples.getByRole("button", { name: "Players and mobs" })).toHaveAttribute(
    "aria-pressed",
    "false",
  );
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true);
});

test("CubeCraft waits for manual playback with reduced motion", async ({ page }) => {
  await page.emulateMedia({ reducedMotion: "reduce" });
  await page.goto("/#cubecraft");
  await page.getByRole("button", { name: "Motion", exact: true }).click();
  const pair = page.locator("#cubecraft");
  await pair.locator("video").first().scrollIntoViewIfNeeded();
  await expect(pair.getByRole("button", { name: "Play both" })).toBeVisible();
  for (const clip of await pair.locator("video").all())
    await expect(clip).toHaveJSProperty("paused", true);
  await pair.getByRole("button", { name: "Play both" }).click();
  for (const clip of await pair.locator("video").all())
    await expect(clip).toHaveJSProperty("paused", false);
});
