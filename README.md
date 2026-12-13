# ChestButler (Hytale)

**ChestButler** is an all-in-one storage management plugin and asset pack for **Hytale** (Singleplayer & Multiplayer). Place a single **Butler Chest** (or connect two into a **Large Butler Chest**) to automatically deposit, sort, mix, search, and extract items across all nearby chests within a 24-block radius.

> **Inspiration & Credits:** Directly inspired by the original [ChestButler](https://github.com/EladKarni/ChestButler) mod by **[EladKarni](https://github.com/EladKarni)** — reimagined and built from scratch for Hytale with a unified Butler Chest HUD, mix mode, network extractor, base organizer, and per-chest filters.

---

## Key Features

- **Unified Butler Chest (Single 18 / Double 36 slots):**
  - Craftable at the Workbench (`1x Small Crude Chest + 3x Iron Bar + 3x Copper Bar`).
  - Place two side-by-side to form a 36-slot Large Butler Chest with full open/close animations and 3D sounds.
- **Smart Auto-Store & Mix Toggle (`Mix: ON / OFF`):**
  - Automatically stacks matching items first, groups by item category, and fills empty chests.
  - With **Mix: ON** (enabled by default), overflows into general chests until each chest is full before moving to the next, while strictly respecting filtered and locked chests.
- **Quick Inventory Deposit (`Deposit All` + `Hotbar: OFF / ON`):**
  - One-click **Deposit All** sends your backpack items straight into the Butler Chest up to its slot capacity, with an optional toggle to include or protect your Hotbar.
  - Full item slot shortcuts: left-click (stack), right-click (single item), double-click (all matching items), and `Shift + Left-Click + Drag` sweep.
- **Network Extractor & Search:**
  - Live free-slot counter showing remaining capacity across nearby general chests.
  - Accent-insensitive multi-word search (`"minerio ferro"`, `"iron"`, etc.) and instant `1` or `Stack` extraction from across your entire chest room.
  - **Organize Chests** button to consolidate partial stacks and group items cleanly by category across nearby chests.
- **Per-Chest Filters (`Shift + F` or `Chest Filters` Tab):**
  - **Default (Type / Mix):** Groups by category or accepts mixed overflow when `Mix: ON` is active.
  - **Filter: Same Type Only:** Dedicated category chest (e.g., Tools with Tools like axes/hoes/pickaxes, Potions with Potions) — never polluted even when `Mix: ON` is active.
  - **Filter: Existing Items:** Accepts only the exact items already inside that chest.
  - **Blocked (Locked):** Completely ignored by ChestButler for storing, extracting, and organizing.
- **Multiplayer Ready & Persistent:**
  - Live UI synchronization across concurrent players, shared `Mix` setting, and persistent full-storage banner warnings saved per world.
  - Built-in English (`en-US`) and Brazilian Portuguese (`pt-BR`) localization.

---

## Installation

1. Download `ChestButler-0.2.0.jar` (supports **Hytale 0.8.0+**).
2. Place it inside your Hytale `UserData/Mods` folder (or server `Mods` directory), removing any older `ChestButler-*.jar`.
3. Launch Hytale — both the server plugin and custom UI/item asset pack load automatically from the single `.jar`.

---

## Credits & Acknowledgments

- Original concept & inspiration: **[EladKarni/ChestButler](https://github.com/EladKarni/ChestButler)** by [EladKarni](https://github.com/EladKarni).
- Hytale implementation & UI: **[Buloque](https://github.com/Buloque)**.

## License

Licensed under the [MIT License](LICENSE).

