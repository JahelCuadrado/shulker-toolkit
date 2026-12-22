# Shulker Toolkit

Everything you need to live out of shulker boxes: see inside them, move items in and out without
placing them, craft, build and refill straight from them.

Fabric mod for Minecraft 26.3 or 26.4.

## Features
- **See inside from the tooltip:** hover a shulker box to see its 27 slots in a chest-style window
  tinted with the box's colour, with the name of the selected item. Turn on ender chest
  interactions to see your ender chest's contents over an End starfield (a stack of ender chests
  too), and bundle interactions for a leather panel on bundles. Choose when contents show: always,
  never, while holding a key or with a toggle key. Optionally, empty boxes show their empty grid
  too.
- **Move items without placing the box:** right-click to put items in or take them out (or split
  it like vanilla bundles: left click puts in, right click takes out), drag across slots to fill or
  empty several at once, hold `Ctrl`/`Cmd` to move one item at a time and use the mouse wheel to
  pick the slot you want. Works with your ender chest and with bundles if you turn them on (off by
  default), in any slot, also inside a chest or your open ender chest. Your ender chest takes
  anything its real inventory does, shulker boxes included. On a stack of ender chests, right click
  splits it as usual, or takes out the item you chose with the wheel.
- **Look inside boxes inside boxes:** select a box or bundle in a tooltip and press Enter or Space
  to peek inside it.
- **Know at a glance:** box icons show a fill bar, and a green **+** when the box already holds the
  item you carry and has room for more.
- **Middle-click windows:** middle-click a shulker box, a bundle or your ender chest (even a stack of
  them) to open its window next to your inventory, a crafting table, a chest, a furnace or a work station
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
  what is left goes back to its box. Only plain items are paid, never enchanted, renamed or damaged
  ones.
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
