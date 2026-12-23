# Shulker Toolkit

<img src="https://cdn.modrinth.com/data/cached_images/41a9831b8bbd7e048a1623ded10d9efce4a14b96.png" alt="Vanilla Friendly: no new blocks or items, made to feel like vanilla, quality of life first" width="720">

<img src="https://raw.githubusercontent.com/JahelCuadrado/shulker-toolkit/main/docs/media/see-inside.webp" alt="Hover a shulker box to see what is inside" width="100%">

**Hover a shulker box to see what is inside**

<br>

<img src="https://raw.githubusercontent.com/JahelCuadrado/shulker-toolkit/main/docs/media/store.webp" alt="Drag the box over your items to fill it, without placing it" width="100%">

**Drag the box over your items to fill it, without placing it**

<br>

<img src="https://raw.githubusercontent.com/JahelCuadrado/shulker-toolkit/main/docs/media/open-window.webp" alt="Middle-click a box to open it beside your inventory" width="100%">

**Middle-click a box to open it beside your inventory**

<br>

<img src="https://raw.githubusercontent.com/JahelCuadrado/shulker-toolkit/main/docs/media/use-like-chest.webp" alt="Use it like a chest: take out exactly what you need" width="100%">

**Use it like a chest: take out exactly what you need**

<br>

<img src="https://raw.githubusercontent.com/JahelCuadrado/shulker-toolkit/main/docs/media/several-boxes.webp" alt="Keep several boxes open at once, up to 6" width="100%">

**Keep several boxes open at once, up to 6**

<br>

<img src="https://raw.githubusercontent.com/JahelCuadrado/shulker-toolkit/main/docs/media/craft-from-boxes.webp" alt="Craft with what your boxes hold, straight from the recipe book. Optional: turn it off in the settings" width="100%">

**Craft with what your boxes hold, straight from the recipe book. Optional: turn it off in the settings**

<br>

<img src="https://raw.githubusercontent.com/JahelCuadrado/shulker-toolkit/main/docs/media/straight-to-the-box.webp" alt="Optional, off by default: what you pick up goes straight into its box. Turn on “Straight to its shulker box”" width="100%">

**Optional, off by default: what you pick up goes straight into its box. Turn on “Straight to its shulker box”**

<br>

Everything you need to live out of shulker boxes: see inside them, move items in and out without placing them, craft, build and refill straight from them.

## Features
- **See inside from the tooltip:** hover a shulker box to see its 27 slots in a chest-style window
  tinted with the box's colour, with the name of the selected item. Your ender chest shows its
  contents over an End starfield, and bundles can show a leather panel. Choose when contents show:
  always, never, while holding a key or with a toggle key. Optionally, empty boxes show their empty
  grid too.
- **Move items without placing the box:** right-click to put items in or take them out (or split
  it like vanilla bundles: left click puts in, right click takes out), drag across slots to fill or
  empty several at once, hold `Ctrl`/`Cmd` to move one item at a time and use the mouse wheel to
  pick the slot you want. Works with your ender chest too (it takes shulker boxes, like its real
  inventory), and with bundles if you turn them on.
- **Look inside boxes inside boxes:** select a box or bundle in a tooltip and press Enter or Space
  to peek inside it.
- **Know at a glance:** box icons show a fill bar, and a green **+** when the box already holds the
  item you carry and has room for more.
- **Middle-click windows:** middle-click a shulker box, a bundle or your ender chest to open its
  window next to your inventory, a crafting table, a chest, a furnace or a work station
  (stonecutter, loom, cartography table, smithing table, grindstone, anvil), and use it like a
  chest. Open up to 6 at once, beside the screen or above and below the recipe book, each with its
  own opening sound; on small screens they shrink to fit. They stay open when you go straight from
  one of these screens to another (for example between work stations with Handy Tables). An eye
  marks the boxes that are open. With a window open, the wheel and right click on its box work
  through the window, and right click on a box or bundle inside a window takes items out of it or
  puts them in. Windows keep clear of the sort buttons other mods add beside the screen. In
  creative, hold `Ctrl` while middle-clicking.
- **Windows that work like your inventory:** drag across a window's slots to spread items, double-click
  to gather a stack, Shift + double-click to move every stack of that item at once, and drop items
  with `Q` or `Ctrl`+`Q`. Optional buttons in each window's title, in the box's colour, sort it, top
  it up from your inventory or empty it into your inventory (with Shift, the other way round).
- **Craft from your boxes:** the recipe book counts the materials inside your shulker boxes and
  takes them out for you; when you clear the grid, whatever it took goes back into the box it came
  from.
- **Pay villagers from your boxes:** click a trade and the payment comes out of your shulker boxes too;
  what you do not spend goes back to its box. Enchanted, renamed or damaged items are never used as
  payment.
- **Pick block from your boxes:** middle-click a block you only have inside a shulker box and you
  get it in your hand: one block or a full stack, your choice, or switch it off.
- **Choose how deep to look:** one setting for crafting, trading, pick block and Litematica, with
  three levels: the boxes and bundles in your inventory; then the bundles inside those boxes and
  everything in your ender chest; then the bundles inside the boxes in your ender chest.
- **Ender chest needs Silk Touch (optional, off by default):** using your ender chest from the
  inventory takes a pickaxe with Silk Touch on you, and opening its window wears it like mining one
  block.
- **Auto refill:** when the stack in your hand runs out (blocks, food, potions), it refills from
  your shulker boxes.
- **Pick up into boxes (optional, off by default):** send items into your boxes when your inventory
  is full, or straight into the box that already holds them.
- **Build schematics from boxes:** Litematica Easy Place, manual placement and the Litematica
  Printer take the blocks they need out of your shulker boxes, and the material list counts what
  your boxes hold as available.
- **Simple settings screen** with no extra libraries (Mod Menu supported), plus keys to switch
  the main options on the fly.
- **Lightweight:** no noticeable impact on performance.
- **Languages:** English, Español (España), Español (México), Português (Brasil), Português (Portugal),
  Français, Deutsch, Italiano, Nederlands, Polski, Türkçe, Русский, Українська, 简体中文, 繁體中文,
  日本語 and 한국어.

## Servers

Install it on both client and server for the full feature set (singleplayer works out of the box).
On servers without the mod you still see the contents of shulker boxes and bundles in tooltips and
the icon markers. Server owners can turn features off for other players in
`config/shulkertoolkit-server.json` (the singleplayer/LAN host is never limited):

```json
{
  "schemaVersion": 1,
  "allowTransfer": true,
  "allowPick": true,
  "allowRefill": true,
  "allowEnderPreview": true,
  "allowMouseDragging": true,
  "allowSingleItemMovement": true,
  "allowPickupIntoBoxes": true,
  "allowCraftFromBoxes": true,
  "allowPinnedWindows": true,
  "requireSilkTouchPickaxe": false
}
```

`allowCraftFromBoxes` covers villager trades too. `requireSilkTouchPickaxe` makes every player follow
the Silk Touch rule for the ender chest; players who still have version 1.3.1 or older then cannot use
its window, so ask them to update.

## Requirements
Minecraft 26.3 or 26.4 · Fabric Loader 0.19.5+ (0.20.1+ on 26.4) · Fabric API · Java 25. Mod Menu and Litematica optional.

## Development

Requires JDK 25. `./gradlew runClient` · `./gradlew build` (compile, format check, JUnit, GameTests)
· `./gradlew spotlessApply`.

## License

MIT.

---

<a href="https://ko-fi.com/jahelcuadrado"><img src="https://raw.githubusercontent.com/JahelCuadrado/shulker-toolkit/main/docs/media/link-ko-fi.png" alt="Support me on Ko-fi" width="172"></a>
<a href="https://github.com/JahelCuadrado"><img src="https://raw.githubusercontent.com/JahelCuadrado/shulker-toolkit/main/docs/media/link-github.png" alt="GitHub" width="172"></a>
<a href="https://github.com/JahelCuadrado/shulker-toolkit/issues"><img src="https://raw.githubusercontent.com/JahelCuadrado/shulker-toolkit/main/docs/media/link-report-bug.png" alt="Report a bug" width="172"></a>
<a href="https://modrinth.com/user/Einstein"><img src="https://raw.githubusercontent.com/JahelCuadrado/shulker-toolkit/main/docs/media/link-more-mods.png" alt="More mods" width="172"></a>

## More mods by JahelCuadrado

| | |
|:-:|:--|
| <a href="https://modrinth.com/mod/ghast-glide"><img src="https://cdn.modrinth.com/data/vWgmebD2/7a9070ab014571a430a2fabcb903c11bb52b78e5.png" alt="Ghast Glide" width="64"></a> | **[Ghast Glide](https://modrinth.com/mod/ghast-glide)**<br>The Happy Ghast as it always should have been: smooth creative-style flight, even through blocks while you build. |
| <a href="https://modrinth.com/mod/handy-tables"><img src="https://cdn.modrinth.com/data/LMvcJYaa/b3a928a44dac22e5bc84b559b0ae18cf77edb860.png" alt="Handy Tables" width="64"></a> | **[Handy Tables](https://modrinth.com/mod/handy-tables)**<br>Open your crafting table, stonecutter, loom, anvil and more straight from your inventory. |
| <a href="https://modrinth.com/mod/cheat-sheet"><img src="https://cdn.modrinth.com/data/PQAuFazs/38b709b9cd07c624a1eb2429aea4ed47a413cad3.png" alt="Cheat Sheet" width="64"></a> | **[Cheat Sheet](https://modrinth.com/mod/cheat-sheet)**<br>Everything you look up on the wiki, one click away in the pause menu: ores, enchantments, potions, trims, trades and more. |
